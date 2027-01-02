//! The hardware the JVM may use (#845): the process's own CPU cores and memory limit, never
//! the host's totals when a limit exists. `jvm.gc = "auto"` and `jvm.max-heap = 0` follow it.

/// Cores below which `auto` keeps the serial collector: G1 does part of its work on threads
/// of its own, which on one or two cores take that time from the ticks.
const G1_MIN_CORES: usize = 3;
/// Memory in MiB (limit, else machine) below which `auto` keeps the serial collector: it has
/// the smallest footprint beside the heap.
const G1_MIN_MEMORY_MIB: u64 = 3072;
/// Heap limit in MiB of `jvm.max-heap = 0` without a memory limit, with the serial collector:
/// its full collections stop the ticks for a time that grows with the live heap.
const SERIAL_HEAP_CAP_MIB: u64 = 2048;
/// Heap limit in MiB of `jvm.max-heap = 0` without a memory limit, with the other collectors
/// (the usual recommendation for a Paper server); the heap only grows as far as the plugins
/// need, so this is a ceiling, not what the JVM takes.
const HEAP_CAP_MIB: u64 = 8192;

/// The CPU cores and memory this process may use.
#[derive(Clone, Copy, Debug, PartialEq)]
pub(crate) struct Hardware {
    /// CPU cores (CPU affinity and cgroup quota, rounded up).
    pub cores: usize,
    /// The process's memory limit in MiB, if any.
    pub limit_mib: Option<u64>,
    /// Where `limit_mib` comes from.
    pub limit_source: &'static str,
    /// The machine's memory in MiB, if known.
    pub machine_mib: Option<u64>,
}

impl Hardware {
    /// Reads the process's own limits.
    pub fn detect() -> Self {
        let (limit_mib, limit_source) = match memory_limit() {
            Some((bytes, source)) => (Some(bytes >> 20), source),
            None => (None, ""),
        };
        Hardware {
            // Applies CPU affinity and the cgroup CPU quota (Linux).
            cores: std::thread::available_parallelism().map_or(1, usize::from),
            limit_mib,
            limit_source,
            machine_mib: machine_memory().map(|bytes| bytes >> 20),
        }
    }

    /// The memory the server may use in MiB: its limit, else the machine's memory.
    fn memory_mib(&self) -> Option<u64> {
        self.limit_mib.or(self.machine_mib)
    }

    /// What the decisions are based on, for the log.
    pub fn describe(&self) -> String {
        let memory = match (self.limit_mib, self.machine_mib) {
            (Some(limit), _) => format!("{limit} MiB {}", self.limit_source),
            (None, Some(machine)) => format!("{machine} MiB machine memory, no memory limit"),
            (None, None) => "unknown memory".to_owned(),
        };
        format!("{} cores, {memory}", self.cores)
    }

    /// Whether `jvm.gc = "auto"` chooses G1 on this hardware alone: enough cores and memory.
    pub fn strong(&self) -> bool {
        self.cores >= G1_MIN_CORES && self.memory_mib().is_some_and(|m| m >= G1_MIN_MEMORY_MIB)
    }

    /// The heap limit in MiB of `jvm.max-heap = 0` and how it was found: half of the memory
    /// limit (up to two thirds with `heavy`, a plugin that keeps a large heap), else half of the
    /// machine's memory up to a cap (lower for the serial collector), always leaving the reserve
    /// for the server and the JVM's other memory ([`crate::heap_for_limit`],
    /// [`crate::heavy_heap_for_limit`]). `rss_mib` is the process's current memory.
    pub fn default_heap(&self, serial: bool, rss_mib: u64, heavy: bool) -> (i64, String) {
        if let (Some(limit), true) = (self.limit_mib, heavy) {
            return (
                crate::heavy_heap_for_limit(limit, rss_mib),
                format!(
                    "up to two thirds of the {}, a plugin keeps a large heap",
                    self.limit_source
                ),
            );
        }
        if let Some(limit) = self.limit_mib {
            return (
                crate::heap_for_limit(limit, rss_mib, u64::MAX),
                format!("half of the {}", self.limit_source),
            );
        }
        let cap = if serial {
            SERIAL_HEAP_CAP_MIB
        } else {
            HEAP_CAP_MIB
        };
        match self.machine_mib {
            Some(machine) => (
                crate::heap_for_limit(machine, rss_mib, cap),
                format!("half of the machine memory, at most {cap} MiB"),
            ),
            None => (
                i64::try_from(SERIAL_HEAP_CAP_MIB).unwrap_or(i64::MAX),
                "machine memory unknown".to_owned(),
            ),
        }
    }
}

/// The process's memory limit in bytes and where it comes from: the cgroup's (also of a
/// parent slice).
#[cfg(not(windows))]
pub(crate) fn memory_limit() -> Option<(u64, &'static str)> {
    crate::cgroup_memory_limit().map(|limit| (limit, "cgroup memory limit"))
}

/// The process's memory limit in bytes and where it comes from: the job object's (the smaller
/// of its process and job limit).
#[cfg(windows)]
pub(crate) fn memory_limit() -> Option<(u64, &'static str)> {
    use windows_sys::Win32::System::JobObjects::{
        JOB_OBJECT_LIMIT_JOB_MEMORY, JOB_OBJECT_LIMIT_PROCESS_MEMORY,
        JOBOBJECT_EXTENDED_LIMIT_INFORMATION, JobObjectExtendedLimitInformation,
        QueryInformationJobObject,
    };

    let size = u32::try_from(size_of::<JOBOBJECT_EXTENDED_LIMIT_INFORMATION>()).ok()?;
    // SAFETY: a plain C struct for which all zero bytes are valid.
    let mut info: JOBOBJECT_EXTENDED_LIMIT_INFORMATION = unsafe { std::mem::zeroed() };
    // SAFETY: a null handle asks for the job of the calling process; `info` is writable and
    // `size` bytes long. Outside a job the call fails and nothing is written.
    let ok = unsafe {
        QueryInformationJobObject(
            std::ptr::null_mut(),
            JobObjectExtendedLimitInformation,
            (&raw mut info).cast(),
            size,
            std::ptr::null_mut(),
        )
    } != 0;
    if !ok {
        return None;
    }
    let flags = info.BasicLimitInformation.LimitFlags;
    let process = (flags & JOB_OBJECT_LIMIT_PROCESS_MEMORY != 0).then_some(info.ProcessMemoryLimit);
    let job = (flags & JOB_OBJECT_LIMIT_JOB_MEMORY != 0).then_some(info.JobMemoryLimit);
    process
        .into_iter()
        .chain(job)
        .map(|limit| limit as u64)
        .filter(|&limit| limit > 0)
        .min()
        .map(|limit| (limit, "job object memory limit"))
}

/// The machine's memory in bytes.
#[cfg(target_os = "linux")]
fn machine_memory() -> Option<u64> {
    std::fs::read_to_string("/proc/meminfo")
        .ok()
        .and_then(|m| crate::kib_field(&m, "MemTotal:"))
        .map(|kib| kib << 10)
}

/// The machine's memory in bytes.
#[cfg(windows)]
fn machine_memory() -> Option<u64> {
    use windows_sys::Win32::System::SystemInformation::{GlobalMemoryStatusEx, MEMORYSTATUSEX};

    // SAFETY: a plain C struct for which all zero bytes are valid.
    let mut status: MEMORYSTATUSEX = unsafe { std::mem::zeroed() };
    status.dwLength = u32::try_from(size_of::<MEMORYSTATUSEX>()).ok()?;
    // SAFETY: `status` is writable and its length field set.
    (unsafe { GlobalMemoryStatusEx(&mut status) } != 0).then_some(status.ullTotalPhys)
}

/// The machine's memory in bytes.
#[cfg(target_os = "macos")]
fn machine_memory() -> Option<u64> {
    let mut bytes: u64 = 0;
    let mut len = size_of::<u64>();
    // SAFETY: a valid, NUL terminated name and an out buffer of `len` bytes.
    let rc = unsafe {
        libc::sysctlbyname(
            c"hw.memsize".as_ptr(),
            (&raw mut bytes).cast(),
            &mut len,
            std::ptr::null_mut(),
            0,
        )
    };
    (rc == 0 && bytes > 0).then_some(bytes)
}

/// The machine's memory in bytes.
#[cfg(not(any(target_os = "linux", target_os = "macos", windows)))]
fn machine_memory() -> Option<u64> {
    None
}

#[cfg(test)]
mod tests {
    use super::*;

    fn hw(cores: usize, limit: Option<u64>, machine: Option<u64>) -> Hardware {
        Hardware {
            cores,
            limit_mib: limit,
            limit_source: "cgroup memory limit",
            machine_mib: machine,
        }
    }

    #[test]
    fn serial_only_on_weak_hardware() {
        // A Pi, a small VPS, a container with two cores or a small limit on a big host.
        assert!(!hw(4, None, Some(1024)).strong());
        assert!(!hw(2, None, Some(65536)).strong());
        assert!(!hw(16, Some(2048), Some(65536)).strong());
        assert!(hw(16, None, Some(62000)).strong());
        assert!(hw(4, Some(4096), Some(65536)).strong());
    }

    #[test]
    fn heap_from_own_limit_or_capped_machine_memory() {
        assert_eq!(
            hw(16, None, Some(62000)).default_heap(false, 100, false).0,
            8192
        );
        assert_eq!(
            hw(16, None, Some(62000)).default_heap(true, 100, false).0,
            2048
        );
        assert_eq!(
            hw(2, None, Some(1024)).default_heap(true, 100, false).0,
            512
        );
        // A limit decides, not the host.
        assert_eq!(
            hw(16, Some(4096), Some(62000))
                .default_heap(false, 100, false)
                .0,
            2048
        );
        assert_eq!(
            hw(16, Some(32768), Some(62000))
                .default_heap(false, 100, false)
                .0,
            16384
        );
    }
}
