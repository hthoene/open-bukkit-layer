//! Fatal signals while the JVM starts (#603).
//!
//! `HotSpot` installs its own handlers for SIGSEGV, SIGBUS, SIGILL and SIGFPE (it uses them for
//! itself) and hands a fault that is not its own first to the handler that was installed before
//! it (signal chaining), and writes its crash report only when there is none. In the server that
//! is the crash recorder, which restores the previous action (Rust's stack overflow handler,
//! then the default) and returns: the fault repeats and kills the process without `HotSpot`'s
//! report, with exit code 139 and nothing in the log. With the default actions in place while
//! the JVM starts, `HotSpot` chains to nothing: a crash leaves its report (on stdout and in
//! `hs_err_pid<pid>.log`) and ends in `abort`, which the server's SIGABRT handler still records
//! against the plugin.

const SIGNALS: [libc::c_int; 4] = [libc::SIGSEGV, libc::SIGBUS, libc::SIGILL, libc::SIGFPE];

/// The actions in place before the JVM started.
pub(crate) struct Saved([Option<libc::sigaction>; SIGNALS.len()]);

/// Sets the default action for the signals `HotSpot` chains; returns the previous ones.
pub(crate) fn before_jvm() -> Saved {
    let mut saved = [None; SIGNALS.len()];
    for (slot, &signal) in saved.iter_mut().zip(&SIGNALS) {
        // SAFETY: plain sigaction calls with zero-initialised structs.
        unsafe {
            let mut action: libc::sigaction = std::mem::zeroed();
            action.sa_sigaction = libc::SIG_DFL;
            libc::sigemptyset(&raw mut action.sa_mask);
            let mut previous: libc::sigaction = std::mem::zeroed();
            if libc::sigaction(signal, &raw const action, &raw mut previous) == 0 {
                *slot = Some(previous);
            }
        }
    }
    Saved(saved)
}

/// Restores the previous action of every signal the JVM did not take over (it did not start).
pub(crate) fn after_jvm(saved: &Saved) {
    for (previous, &signal) in saved.0.iter().zip(&SIGNALS) {
        let Some(previous) = previous else {
            continue;
        };
        // SAFETY: plain sigaction calls with valid structs.
        unsafe {
            let mut current: libc::sigaction = std::mem::zeroed();
            if libc::sigaction(signal, std::ptr::null(), &raw mut current) == 0
                && current.sa_sigaction == libc::SIG_DFL
            {
                libc::sigaction(signal, previous, std::ptr::null_mut());
            }
        }
    }
}
