#[cfg(target_os = "linux")]
mod usb_sync;

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    let builder = tauri::Builder::default();
    #[cfg(target_os = "linux")]
    let builder = builder.invoke_handler(tauri::generate_handler![
        usb_sync::usb_sync_exchange,
        usb_sync::usb_sync_cancel
    ]);
    builder
        .run(tauri::generate_context!())
        .expect("error while running keyVault");
}
