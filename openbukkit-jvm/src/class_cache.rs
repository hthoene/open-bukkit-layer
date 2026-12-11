//! The class cache (`jvm.class-cache`, #580): a CDS archive of the classes a start loads (the
//! layer's, the plugins' and Mojang's), so later starts map them instead of loading, parsing and
//! verifying them again.
//!
//! A start without a valid archive records the classes it loads (`-XX:DumpLoadedClassList`)
//! and tells the Java side where the archive belongs (`openbukkit.jvm.class-cache`) and its JVM
//! options (`openbukkit.jvm.class-cache.args`, never read back from a file). Once nobody is
//! online the Java side writes the archive in a separate `java -Xshare:dump` process with these
//! options, and then turns the pending key into
//! the archive's key. The running JVM never dumps itself: after `VM.cds dynamic_dump` `HotSpot`
//! (25) keeps a lambda proxy table pointing into the freed dump buffer and crashes at the next
//! lambda it links (#603). A start whose key equals the archive's maps it. The key holds
//! everything the archive depends on: the JVM, its options and every jar of the layer and the
//! plugins.

use std::fmt::Write as _;
use std::path::{Path, PathBuf};
use std::time::{Duration, UNIX_EPOCH};

/// What the class cache adds to the JVM's options.
pub(crate) enum Use {
    /// Maps the archive (`.0`); `.1`: Mojang's classes as NMS mode defines them, written with it.
    Map(PathBuf, Option<PathBuf>),
    /// Records this start's classes (`.0`: the archive, `.1`: the class list, `.2`: the JVM
    /// options the dump process runs with); the Java side writes the archive.
    Record(PathBuf, PathBuf, Vec<String>),
    /// Neither: the last write of this archive failed (`jvm-classes.failed` holds its key) not
    /// long ago, so starts do not try again and again (#618).
    Failed,
}

impl Use {
    /// The JVM options of this use.
    pub(crate) fn options(&self) -> Vec<String> {
        // CDS reports the classes it leaves out of an archive (warnings) and that the runtime's
        // own archive was made without the layer's `--enable-native-access` (it then only stops
        // mapping the module graph): nothing for the server log; a missing archive shows in
        // the layer's own line.
        let quiet = "-Xlog:cds=off".to_owned();
        match self {
            Use::Map(archive, mojang) => {
                let mut options = vec![
                    format!("-XX:SharedArchiveFile={}", archive.display()),
                    quiet,
                ];
                if let Some(mojang) = mojang {
                    options.push(format!("-D{MOJANG_PROPERTY}={}", mojang.display()));
                }
                options
            }
            Use::Record(archive, list, args) => vec![
                format!("-XX:DumpLoadedClassList={}", list.display()),
                format!("-Dopenbukkit.jvm.class-cache={}", archive.display()),
                format!("-D{ARGS_PROPERTY}={}", args.join(ARGS_SEPARATOR)),
                quiet,
            ],
            Use::Failed => Vec::new(),
        }
    }
}

/// The property that hands the dump process's JVM options to the Java side.
const ARGS_PROPERTY: &str = "openbukkit.jvm.class-cache.args";
/// The property that names the archive's copy of Mojang's classes as NMS mode defines them
/// (`MojangLoader` reads them from there instead of changing them again).
const MOJANG_PROPERTY: &str = "openbukkit.jvm.class-cache.mojang";
/// That copy in the cache folder: written with the archive and valid with it, so not part of
/// the key.
const MOJANG_JAR: &str = "jvm-classes-mojang.jar";
/// Between two options in [`ARGS_PROPERTY`] (the unit separator; no option contains it).
const ARGS_SEPARATOR: &str = "\u{1f}";

/// Creates the layer's cache folder `dir/cache` (rewritten classes, the class cache, unpacked
/// jars: code the JVM runs), only accessible to the server's user on Unix.
pub(crate) fn private_cache(dir: &Path) -> Option<PathBuf> {
    let cache = dir.join("cache");
    std::fs::create_dir_all(&cache).ok()?;
    #[cfg(unix)]
    {
        use std::os::unix::fs::PermissionsExt as _;
        std::fs::set_permissions(&cache, std::fs::Permissions::from_mode(0o700)).ok()?;
    }
    Some(cache)
}

/// Whether the admin's options manage class sharing themselves.
fn own_sharing(options: &[String]) -> bool {
    options.iter().any(|o| {
        o.starts_with("-Xshare")
            || o.starts_with("-XX:SharedArchiveFile")
            || o.starts_with("-XX:ArchiveClassesAtExit")
            || o.starts_with("-XX:AOTCache")
            || o.starts_with("-XX:AOTMode")
            || o.contains("AutoCreateSharedArchive")
    })
}

/// Whether the runtime has a CDS base archive (`lib/server/classes*.jsa`): without one (a build
/// without CDS) the runtime cannot share classes.
fn has_base_archive(libjvm: &Path) -> bool {
    libjvm
        .parent()
        .and_then(|d| std::fs::read_dir(d).ok())
        .is_some_and(|entries| {
            entries.flatten().any(|e| {
                let name = e.file_name().to_string_lossy().into_owned();
                name.starts_with("classes")
                    && Path::new(&name).extension().is_some_and(|ext| ext == "jsa")
            })
        })
}

/// Appends `path size mtime` of `path` and, for a directory, of every jar below it.
fn stamp(path: &Path, jars_only: bool, out: &mut String) {
    let Ok(meta) = std::fs::metadata(path) else {
        return;
    };
    if meta.is_dir() {
        let Ok(read) = std::fs::read_dir(path) else {
            return;
        };
        let mut paths: Vec<PathBuf> = read.filter_map(|e| e.ok().map(|e| e.path())).collect();
        paths.sort();
        for p in paths {
            stamp(&p, true, out);
        }
        return;
    }
    if (jars_only && path.extension().is_none_or(|e| e != "jar"))
        || path.file_name().is_some_and(|n| n == MOJANG_JAR)
    {
        return;
    }
    let mtime = meta
        .modified()
        .ok()
        .and_then(|t| t.duration_since(UNIX_EPOCH).ok())
        .map_or(0, |d| d.as_nanos());
    let _ = writeln!(out, "{} {} {mtime}", path.display(), meta.len());
}

/// The archive's key: the JVM library, the options and the jars of the layer (`dir`, with the
/// libraries and Mojang's unpacked server) and of the plugins (`dir`'s parent).
fn key(libjvm: &Path, options: &[String], dir: &Path) -> String {
    let mut out = String::from("openbukkit class cache 2\n");
    stamp(libjvm, false, &mut out);
    for o in options {
        out.push_str(o);
        out.push('\n');
    }
    stamp(dir, true, &mut out);
    if let Some(plugins) = dir.parent()
        && let Ok(read) = std::fs::read_dir(plugins)
    {
        let mut jars: Vec<PathBuf> = read
            .filter_map(|e| e.ok().map(|e| e.path()))
            .filter(|p| p.is_file())
            .collect();
        jars.sort();
        for jar in jars {
            stamp(&jar, true, &mut out);
        }
    }
    out
}

/// Class sharing maps its archives (the runtime's and the class cache) where they were written
/// instead of relocating them: relocation writes to every page of an archive, so a mapped
/// 140 MiB class cache became 140 MiB of private memory; mapped in place, only the pages the
/// JVM reads count, and those are file pages the system shares and can drop (#594). Falls back
/// to relocation by itself when the address is taken. Nothing when the admin's options manage
/// class sharing or the runtime has none.
pub(crate) fn mapping_options(libjvm: &Path, options: &[String]) -> Vec<String> {
    if own_sharing(options)
        || !has_base_archive(libjvm)
        || options.iter().any(|o| o.contains("ArchiveRelocationMode"))
    {
        return Vec::new();
    }
    vec![
        "-XX:+UnlockDiagnosticVMOptions".to_owned(),
        "-XX:ArchiveRelocationMode=0".to_owned(),
    ]
}

/// How long a failed write keeps later starts of the same key from trying again.
const FAILED_BACKOFF: Duration = Duration::from_secs(7 * 24 * 3600);

/// Whether the Java side's last write of an archive with `key` failed less than
/// [`FAILED_BACKOFF`] ago (`marker` holds the key it tried).
fn failed_recently(marker: &Path, key: &str) -> bool {
    let recent = std::fs::metadata(marker)
        .and_then(|m| m.modified())
        .ok()
        .and_then(|t| t.elapsed().ok())
        .is_some_and(|age| age < FAILED_BACKOFF);
    recent && std::fs::read_to_string(marker).is_ok_and(|k| k == key)
}

/// How this start uses the class cache in `dir/cache`; `None` when it is off, the admin's
/// options manage class sharing, or the runtime cannot share classes.
pub(crate) fn decide(enabled: bool, libjvm: &Path, options: &[String], dir: &Path) -> Option<Use> {
    if !enabled || own_sharing(options) || !has_base_archive(libjvm) {
        return None;
    }
    let cache = dir.join("cache");
    let archive = cache.join("jvm-classes.jsa");
    let key_file = cache.join("jvm-classes.key");
    let key = key(libjvm, options, dir);
    let mojang = cache.join(MOJANG_JAR);
    if archive.is_file() && std::fs::read_to_string(&key_file).is_ok_and(|k| k == key) {
        return Some(Use::Map(archive, mojang.is_file().then_some(mojang)));
    }
    let _ = std::fs::remove_file(&key_file);
    let _ = std::fs::remove_file(&archive);
    let _ = std::fs::remove_file(&mojang);
    if failed_recently(&cache.join("jvm-classes.failed"), &key) {
        return Some(Use::Failed);
    }
    private_cache(dir)?;
    // Written by layers before 0.1.21; the options now go to the Java side in memory.
    let _ = std::fs::remove_file(cache.join("jvm-classes.args"));
    std::fs::write(cache.join("jvm-classes.key.pending"), key).ok()?;
    // The dump process runs with the same options, so the archive fits this JVM.
    Some(Use::Record(
        archive,
        cache.join("jvm-classes.classlist"),
        options.to_vec(),
    ))
}
