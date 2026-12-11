//! The only way to JNI. A JNI environment belongs to one thread, and the JVM must know that
//! thread (its stack bounds are taken when it attaches); [`Attached`] is the environment of the
//! calling thread, attached for as long as it lives and detached again if it attached it.
//! clippy.toml disallows the raw `JNIEnv` type everywhere else.

#![expect(
    clippy::disallowed_types,
    reason = "the guard that hands out the raw environment"
)]

use std::ffi::c_void;
use std::marker::PhantomData;

use jni_sys::{JNI_OK, JNIEnv, JavaVM, jint, jvalue};

/// JNI version 21, which the layer needs.
pub(crate) const VERSION: jint = 0x0015_0000;

/// The JNI environment of the calling thread while it is attached to the JVM.
#[derive(Debug)]
pub(crate) struct Attached {
    vm: *mut JavaVM,
    env: *mut JNIEnv,
    /// This guard attached the thread and detaches it when dropped.
    detach: bool,
    /// The environment belongs to this thread.
    _thread: PhantomData<*mut ()>,
}

impl Attached {
    /// The environment of the calling thread, which is attached first if it is not yet.
    ///
    /// # Safety
    /// `vm` is the running JVM.
    pub(crate) unsafe fn current(vm: *mut JavaVM) -> Result<Attached, String> {
        let mut env: *mut c_void = std::ptr::null_mut();
        // SAFETY: `vm` is the running JVM (caller); its invocation table is filled by it.
        let invoke = unsafe { &**vm };
        // SAFETY: as above, with a valid out pointer.
        if unsafe { (invoke.v1_2.GetEnv)(vm, &raw mut env, VERSION) } == JNI_OK {
            return Ok(Attached::of(vm, env, false));
        }
        // SAFETY: as above; the thread is not attached.
        let rc =
            unsafe { (invoke.v1_1.AttachCurrentThread)(vm, &raw mut env, std::ptr::null_mut()) };
        if rc != JNI_OK || env.is_null() {
            return Err(format!("cannot attach the thread to the JVM ({rc})"));
        }
        Ok(Attached::of(vm, env, true))
    }

    /// The environment `JNI_CreateJavaVM` gave the thread that created the JVM: it stays
    /// attached for the life of the JVM.
    pub(crate) fn created(vm: *mut JavaVM, env: *mut c_void) -> Attached {
        Attached::of(vm, env, false)
    }

    fn of(vm: *mut JavaVM, env: *mut c_void, detach: bool) -> Attached {
        Attached {
            vm,
            env: env.cast(),
            detach,
            _thread: PhantomData,
        }
    }

    /// Calls the static `int` method `name` (`signature`) of `class` with `args`.
    pub(crate) fn call_static_int(
        &self,
        class: &std::ffi::CStr,
        name: &std::ffi::CStr,
        signature: &std::ffi::CStr,
        args: &[jvalue],
    ) -> Result<jint, String> {
        let env = self.env;
        // SAFETY: `env` is the environment of this thread (the guard is not `Send`), attached
        // while the guard lives; the JNI table is filled by the JVM; the strings end in NUL.
        unsafe {
            let f = &**env;
            let found = (f.v1_1.FindClass)(env, class.as_ptr());
            if found.is_null() {
                (f.v1_1.ExceptionDescribe)(env);
                return Err(format!("class {} not found", class.to_string_lossy()));
            }
            let method = (f.v1_1.GetStaticMethodID)(env, found, name.as_ptr(), signature.as_ptr());
            if method.is_null() {
                (f.v1_1.ExceptionDescribe)(env);
                (f.v1_1.DeleteLocalRef)(env, found);
                return Err(format!(
                    "{}.{}{} not found",
                    class.to_string_lossy(),
                    name.to_string_lossy(),
                    signature.to_string_lossy()
                ));
            }
            let rc = (f.v1_1.CallStaticIntMethodA)(env, found, method, args.as_ptr());
            (f.v1_1.DeleteLocalRef)(env, found);
            if (f.v1_2.ExceptionCheck)(env) {
                (f.v1_1.ExceptionDescribe)(env);
                return Err(format!(
                    "{}.{} threw",
                    class.to_string_lossy(),
                    name.to_string_lossy()
                ));
            }
            Ok(rc)
        }
    }
}

impl Drop for Attached {
    fn drop(&mut self) {
        if self.detach {
            // SAFETY: this guard attached the calling thread, which runs no Java code now.
            unsafe { ((**self.vm).v1_1.DetachCurrentThread)(self.vm) };
        }
    }
}

#[cfg(test)]
mod tests {
    //! A real JVM (the one of `JAVA_HOME`; the tests are skipped without one): fresh threads
    //! that never were attached call into it at the same time, each through [`Attached`].

    use super::*;
    use std::sync::OnceLock;

    /// The process-wide JVM of the tests (a process can create only one).
    fn jvm() -> Option<*mut JavaVM> {
        static VM: OnceLock<Option<usize>> = OnceLock::new();
        let vm = VM.get_or_init(|| {
            let home = std::path::PathBuf::from(std::env::var_os("JAVA_HOME")?);
            let path = crate::libjvm(&home);
            // SAFETY: libjvm's initialisers are safe to run; the library is never unloaded.
            let lib = Box::leak(Box::new(unsafe { crate::open_libjvm(&path) }.ok()?));
            // SAFETY: the symbol has the JNI invocation signature.
            let create: libloading::Symbol<crate::CreateJavaVm> =
                unsafe { lib.get(b"JNI_CreateJavaVM\0") }.ok()?;
            let mut args = jni_sys::JavaVMInitArgs {
                version: VERSION,
                nOptions: 0,
                options: std::ptr::null_mut(),
                ignoreUnrecognized: false,
            };
            let mut vm: *mut JavaVM = std::ptr::null_mut();
            let mut env: *mut c_void = std::ptr::null_mut();
            // SAFETY: valid arguments; the creating thread stays attached (a test thread that
            // ends, which the JVM tolerates for the life of the test process).
            let rc = unsafe { create(&raw mut vm, &raw mut env, (&raw mut args).cast()) };
            (rc == JNI_OK).then_some(vm as usize)
        });
        vm.map(|vm| vm as *mut JavaVM)
    }

    #[test]
    fn fresh_threads_attach_call_and_detach() {
        let Some(vm) = jvm() else {
            eprintln!("skipped: no JVM in JAVA_HOME");
            return;
        };
        let vm = vm as usize;
        let threads: Vec<_> = (0..16)
            .map(|i| {
                std::thread::spawn(move || {
                    let vm = vm as *mut JavaVM;
                    let text = std::ffi::CString::new(format!("{}", 1000 + i)).unwrap();
                    for _ in 0..50 {
                        // SAFETY: the test's running JVM.
                        let attached = unsafe { Attached::current(vm) }.unwrap();
                        assert!(attached.detach, "a fresh thread is not attached yet");
                        let env = attached.env;
                        // SAFETY: the environment of this thread.
                        let string = unsafe { ((**env).v1_1.NewStringUTF)(env, text.as_ptr()) };
                        let parsed = attached
                            .call_static_int(
                                c"java/lang/Integer",
                                c"parseInt",
                                c"(Ljava/lang/String;)I",
                                &[jvalue { l: string }],
                            )
                            .unwrap();
                        assert_eq!(parsed, 1000 + i);
                        // Nested: the same thread, already attached, keeps its attachment.
                        // SAFETY: as above.
                        let nested = unsafe { Attached::current(vm) }.unwrap();
                        assert!(!nested.detach);
                        drop(nested);
                        drop(attached);
                        let mut env: *mut c_void = std::ptr::null_mut();
                        // SAFETY: the running JVM; a valid out pointer.
                        let rc = unsafe { ((**vm).v1_2.GetEnv)(vm, &raw mut env, VERSION) };
                        assert_ne!(rc, JNI_OK, "the guard detached the thread again");
                    }
                })
            })
            .collect();
        for t in threads {
            t.join().unwrap();
        }
    }
}
