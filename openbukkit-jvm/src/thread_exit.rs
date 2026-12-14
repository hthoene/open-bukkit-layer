//! Windows: native threads that entered Java leave the JVM before they end, outside the loader
//! lock.
//!
//! The JVM attaches a native thread on its first upcall and detaches it when the thread ends, in
//! a C++ thread-local destructor of `jvm.dll`. Windows runs those destructors under its loader
//! lock, and the detach waits for a running safepoint. A safepoint waits for every Java thread
//! that was just created, and a new thread cannot start while the loader lock is held: the JVM
//! and the server would stop for good (a server thread that called the plugin generator's biome
//! provider and ended while a Java thread pool started a thread). So the layer marks each such
//! thread on its first upcall ([`mark_native_thread`], called once per thread from Java) with a
//! fiber-local storage value, whose callback Windows runs when the thread ends before it takes
//! the loader lock: it detaches the thread there, and the JVM's own destructor later finds it
//! detached already.

/// Marks the calling thread to be detached from the JVM when it ends; nothing outside Windows.
/// Java calls it once per thread, on the thread's first upcall.
pub(crate) extern "C" fn mark_native_thread() {
    #[cfg(windows)]
    windows::mark();
}

#[cfg(windows)]
mod windows {
    use std::ffi::c_void;
    use std::sync::OnceLock;
    use std::sync::atomic::Ordering;

    use jni_sys::{JNI_OK, JavaVM};
    use windows_sys::Win32::System::Threading::{
        FLS_OUT_OF_INDEXES, FlsAlloc, FlsSetValue, GetCurrentThreadId,
    };

    use crate::attach::VERSION;

    /// The fiber-local storage slot whose callback detaches an ending thread.
    static SLOT: OnceLock<Option<u32>> = OnceLock::new();

    pub(super) fn mark() {
        // The thread that created the JVM was not attached by an upcall: it stays as it is.
        // SAFETY: no preconditions.
        if crate::JVM_CREATOR.load(Ordering::Acquire) == unsafe { GetCurrentThreadId() } {
            return;
        }
        let slot = SLOT.get_or_init(|| {
            // SAFETY: a valid callback for the slot's values.
            let slot = unsafe { FlsAlloc(Some(detach)) };
            (slot != FLS_OUT_OF_INDEXES).then_some(slot)
        });
        if let Some(slot) = *slot {
            // Any value but null: Windows calls the callback only for a set value.
            // SAFETY: a slot of this process.
            unsafe { FlsSetValue(slot, std::ptr::NonNull::<c_void>::dangling().as_ptr()) };
        }
    }

    /// The slot's callback when a marked thread ends: detaches it from the JVM if it is still
    /// attached (a thread the JVM started itself is detached by the JVM before it ends).
    unsafe extern "system" fn detach(_value: *const c_void) {
        let vm: *mut JavaVM = crate::VM.load(Ordering::Acquire);
        if vm.is_null() {
            return;
        }
        let mut env: *mut c_void = std::ptr::null_mut();
        // SAFETY: `vm` is the running JVM; its invocation table is filled by it.
        let invoke = unsafe { &**vm };
        // SAFETY: as above, with a valid out pointer.
        if unsafe { (invoke.v1_2.GetEnv)(vm, &raw mut env, VERSION) } == JNI_OK {
            // SAFETY: the calling thread is attached and runs no Java code at its end.
            unsafe { (invoke.v1_1.DetachCurrentThread)(vm) };
        }
    }
}
