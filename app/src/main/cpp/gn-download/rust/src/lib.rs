//! GameNative unified game-download engine (`libgndownload.so`).
//!
//! All real store download pipelines run in Rust, under [`store_dl`]:
//! - Steam CDN depot downloads (`store_dl::steam`: `depot_downloader` / `depot_writer` /
//!   `cdn_client`), fed by JavaSteam-resolved depot keys, manifest request codes and CDN server
//!   lists from Kotlin (`store_dl::steam::jni`).
//! - Epic / GOG / Amazon chunk engines (`store_dl::{epic, gog, amazon}`), fed manifest/plan JSON
//!   by the Kotlin store services through `GameDownloadService`.
//!
//! Shared plumbing ([`fetch_core`], [`md5_small`]) stays at the crate root.
//!
//! Login / CM traffic stays in JavaSteam on the Kotlin side; this crate only moves bytes.

pub mod fetch_core;
pub mod queue_delay;
pub mod jni_tree_delete;
pub mod md5_small;
pub(crate) mod progress_gate;
pub mod store_dl;
pub mod tree_delete;

/// Log para o logcat do Android (eprintln! não aparece lá). Prefixo gn- para filtrar.
pub fn logi(msg: &str) {
    use std::ffi::CString;
    let Ok(c) = CString::new(msg.replace('\0', "")) else { return };
    extern "C" {
        fn __android_log_write(prio: i32, tag: *const std::ffi::c_char, text: *const std::ffi::c_char) -> i32;
    }
    unsafe { __android_log_write(4, c"gn-download".as_ptr(), c.as_ptr()); }
}
