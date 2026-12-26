use serde_json::{json, Value};
use std::fs;
use std::io;
use std::os::raw::{c_int, c_void};
use std::sync::atomic::{AtomicBool, Ordering};
use std::time::{Duration, Instant};

const FRAME_MAGIC: [u8; 4] = *b"KVUS";
const PROTOCOL_VERSION: u8 = 1;
const FRAME_HEADER_LEN: usize = 12;
const MAX_ENVELOPE_BYTES: usize = 5 * 1024 * 1024;
const MAX_HELLO_BYTES: usize = 256;
const MAX_ERROR_BYTES: usize = 512;

const FRAME_HELLO: u8 = 1;
const FRAME_ENVELOPE: u8 = 2;
const FRAME_ACK: u8 = 3;
const FRAME_DONE: u8 = 4;
const FRAME_ERROR: u8 = 5;

const MIN_KDF_ITERATIONS: u64 = 310_000;
const MAX_KDF_ITERATIONS: u64 = 2_000_000;

const ACCESSORY_VID: u16 = 0x18D1;
const ACCESSORY_PIDS: [u16; 6] = [0x2D00, 0x2D01, 0x2D02, 0x2D03, 0x2D04, 0x2D05];

const ANDROID_VENDOR_IDS: [u16; 29] = [
    0x04E8, // Samsung
    0x18D1, // Google / Nexus / Pixel
    0x0BB4, // HTC
    0x0FCE, // Sony
    0x12D1, // Huawei
    0x22B8, // Motorola
    0x1004, // LG
    0x05C6, // Qualcomm
    0x2A70, // OnePlus / Nothing
    0x2717, // Xiaomi
    0x22D9, // OPPO
    0x2D95, // Vivo
    0x0E8D, // MediaTek
    0x19D2, // ZTE
    0x0489, // Foxconn
    0x0B05, // ASUS
    0x1949, // Amazon
    0x2116, // T-Mobile / OEM
    0x2916, // Yota / OEM
    0x1BBB, // T&A / Alcatel
    0x1F3A, // Allwinner / OEM
    0x17EF, // Lenovo
    0x413C, // Dell / OEM
    0x2B4C, // Fairphone
    0x0B0E, // OEM Android
    0x2008, // OEM Android
    0x24E3, // Essential / OEM
    0x1782, // Spreadtrum
    0x2080, // Nvidia / OEM
];

const IOCTL_WRITE: u64 = 1;
const IOCTL_READ: u64 = 2;

const fn ioc(dir: u64, kind: u8, nr: u8, size: usize) -> libc::c_ulong {
    (((dir << 30) | ((size as u64) << 16) | ((kind as u64) << 8) | (nr as u64))
        & (u32::MAX as u64)) as libc::c_ulong
}

#[repr(C)]
struct ControlTransfer {
    request_type: u8,
    request: u8,
    value: u16,
    index: u16,
    length: u16,
    timeout: u32,
    data: *mut c_void,
}

#[repr(C)]
struct BulkTransfer {
    endpoint: u32,
    length: u32,
    timeout: u32,
    data: *mut c_void,
}

fn control_ioctl() -> libc::c_ulong {
    ioc(
        IOCTL_READ | IOCTL_WRITE,
        b'U',
        0,
        std::mem::size_of::<ControlTransfer>(),
    )
}

fn bulk_ioctl() -> libc::c_ulong {
    ioc(
        IOCTL_READ | IOCTL_WRITE,
        b'U',
        2,
        std::mem::size_of::<BulkTransfer>(),
    )
}

fn claim_ioctl() -> libc::c_ulong {
    ioc(IOCTL_READ, b'U', 15, std::mem::size_of::<u32>())
}

fn release_ioctl() -> libc::c_ulong {
    ioc(IOCTL_READ, b'U', 16, std::mem::size_of::<u32>())
}

#[repr(C)]
struct UsbDevfsIoctl {
    ifno: c_int,
    ioctl_code: c_int,
    data: *mut c_void,
}

fn usbdevfs_ioctl_cmd() -> libc::c_ulong {
    ioc(
        IOCTL_READ | IOCTL_WRITE,
        b'U',
        18,
        std::mem::size_of::<UsbDevfsIoctl>(),
    )
}

const USBDEVFS_DISCONNECT_CODE: c_int = 0x5516;

static CANCEL_REQUESTED: AtomicBool = AtomicBool::new(false);

#[derive(Clone, Debug)]
struct UsbDeviceInfo {
    vendor_id: u16,
    product_id: u16,
    devnode: String,
    android_like_interface: bool,
}

fn read_hex_u16(path: &std::path::Path, name: &str) -> Option<u16> {
    let raw = fs::read_to_string(path.join(name)).ok()?;
    let trimmed = raw.trim();
    let hex = trimmed
        .strip_prefix("0x")
        .or_else(|| trimmed.strip_prefix("0X"))
        .unwrap_or(trimmed);
    u16::from_str_radix(hex, 16).ok()
}

fn read_u32(path: &std::path::Path, name: &str) -> Option<u32> {
    fs::read_to_string(path.join(name)).ok()?.trim().parse::<u32>().ok()
}

fn has_android_like_interface(path: &std::path::Path, device_key: &str) -> bool {
    let prefix = format!("{device_key}:");
    let entries = match fs::read_dir(path) {
        Ok(entries) => entries,
        Err(_) => return false,
    };
    for entry in entries.flatten() {
        let name = entry.file_name();
        if !name.to_string_lossy().starts_with(&prefix) {
            continue;
        }
        let class = entry
            .path()
            .join("bInterfaceClass")
            .to_str()
            .and_then(|file| fs::read_to_string(file).ok())
            .and_then(|raw| u8::from_str_radix(raw.trim(), 16).ok());
        if matches!(class, Some(0x06 | 0xFF | 0xEF)) {
            return true;
        }
    }
    false
}

fn list_usb_devices() -> Vec<UsbDeviceInfo> {
    let mut devices = Vec::new();
    let entries = match fs::read_dir("/sys/bus/usb/devices") {
        Ok(entries) => entries,
        Err(_) => return devices,
    };
    for entry in entries.flatten() {
        let path = entry.path();
        if !path.join("idVendor").exists() || !path.join("idProduct").exists() {
            continue;
        }
        let vendor_id = match read_hex_u16(&path, "idVendor") {
            Some(v) => v,
            None => continue,
        };
        let product_id = match read_hex_u16(&path, "idProduct") {
            Some(v) => v,
            None => continue,
        };
        let busnum = match read_u32(&path, "busnum") {
            Some(v) => v,
            None => continue,
        };
        let devnum = match read_u32(&path, "devnum") {
            Some(v) => v,
            None => continue,
        };
        let device_key = entry.file_name().to_string_lossy().into_owned();
        let android_like_interface = has_android_like_interface(&path, &device_key);
        devices.push(UsbDeviceInfo {
            vendor_id,
            product_id,
            devnode: format!("/dev/bus/usb/{busnum:03}/{devnum:03}"),
            android_like_interface,
        });
    }
    devices
}

fn is_accessory(device: &UsbDeviceInfo) -> bool {
    device.vendor_id == ACCESSORY_VID && ACCESSORY_PIDS.contains(&device.product_id)
}

fn is_android_candidate(device: &UsbDeviceInfo) -> bool {
    ANDROID_VENDOR_IDS.contains(&device.vendor_id)
        || device.vendor_id == ACCESSORY_VID
        || device.product_id == 0x2D00
}

struct UsbFd {
    fd: c_int,
    claimed_interface: Option<u32>,
}

impl Drop for UsbFd {
    fn drop(&mut self) {
        if let Some(iface) = self.claimed_interface {
            let mut value = iface;
            unsafe {
                libc::ioctl(
                    self.fd,
                    release_ioctl(),
                    &mut value as *mut u32 as *mut c_void,
                );
            }
        }
        unsafe {
            libc::close(self.fd);
        }
    }
}

impl UsbFd {
    fn open(path: &str) -> Result<Self, String> {
        let c_path = std::ffi::CString::new(path).map_err(|_| "Invalid USB device path.".to_string())?;
        let fd = unsafe { libc::open(c_path.as_ptr(), libc::O_RDWR | libc::O_CLOEXEC) };
        if fd < 0 {
            let err = io::Error::last_os_error();
            let message = if err.raw_os_error() == Some(libc::EACCES)
                || err.raw_os_error() == Some(libc::EPERM)
            {
                "USB permission denied. Install/reinstall the keyVault .deb so its udev rules apply, then reconnect the phone."
            } else {
                "Unable to open the USB device. Reconnect the phone and try again."
            };
            return Err(message.to_string());
        }
        Ok(Self {
            fd,
            claimed_interface: None,
        })
    }

    fn control_transfer(
        &self,
        request_type: u8,
        request: u8,
        value: u16,
        index: u16,
        data: &mut [u8],
        timeout_ms: u32,
    ) -> Result<usize, io::Error> {
        let mut transfer = ControlTransfer {
            request_type,
            request,
            value,
            index,
            length: data.len().min(u16::MAX as usize) as u16,
            timeout: timeout_ms,
            data: if data.is_empty() {
                std::ptr::null_mut()
            } else {
                data.as_mut_ptr() as *mut c_void
            },
        };
        let result = unsafe { libc::ioctl(self.fd, control_ioctl(), &mut transfer) };
        if result < 0 {
            Err(io::Error::last_os_error())
        } else {
            Ok(result as usize)
        }
    }

    fn bulk_transfer(
        &self,
        endpoint: u8,
        data: &mut [u8],
        timeout_ms: u32,
    ) -> Result<usize, io::Error> {
        let mut transfer = BulkTransfer {
            endpoint: endpoint as u32,
            length: data.len() as u32,
            timeout: timeout_ms,
            data: data.as_mut_ptr() as *mut c_void,
        };
        let result = unsafe { libc::ioctl(self.fd, bulk_ioctl(), &mut transfer) };
        if result < 0 {
            Err(io::Error::last_os_error())
        } else {
            Ok(result as usize)
        }
    }

    fn disconnect_interface(&self, interface: u32) -> Result<(), io::Error> {
        let mut request = UsbDevfsIoctl {
            ifno: interface as c_int,
            ioctl_code: USBDEVFS_DISCONNECT_CODE,
            data: std::ptr::null_mut(),
        };
        let result = unsafe {
            libc::ioctl(
                self.fd,
                usbdevfs_ioctl_cmd(),
                &mut request as *mut UsbDevfsIoctl,
            )
        };
        if result < 0 {
            Err(io::Error::last_os_error())
        } else {
            Ok(())
        }
    }

    fn claim_interface(&mut self, interface: u32) -> Result<(), String> {
        let try_claim = || -> Result<(), io::Error> {
            let mut value = interface;
            let result = unsafe {
                libc::ioctl(
                    self.fd,
                    claim_ioctl(),
                    &mut value as *mut u32 as *mut c_void,
                )
            };
            if result < 0 {
                Err(io::Error::last_os_error())
            } else {
                Ok(())
            }
        };
        if let Err(err) = try_claim() {
            if err.raw_os_error() != Some(libc::EBUSY) {
                return Err(format!(
                    "Unable to claim the USB accessory interface ({}). Reconnect the phone and try again.",
                    err
                ));
            }
            self.disconnect_interface(interface).map_err(|disconnect_err| {
                format!(
                    "Unable to detach the USB accessory driver ({}). Reconnect the phone and try again.",
                    disconnect_err
                )
            })?;
            try_claim().map_err(|retry_err| {
                format!(
                    "Unable to claim the USB accessory interface ({}). Reconnect the phone and try again.",
                    retry_err
                )
            })?;
        }
        self.claimed_interface = Some(interface);
        Ok(())
    }
}

fn check_cancelled() -> Result<(), String> {
    if CANCEL_REQUESTED.load(Ordering::SeqCst) {
        Err("USB sync cancelled.".to_string())
    } else {
        Ok(())
    }
}

fn aoa_get_protocol(fd: &UsbFd) -> Result<u16, io::Error> {
    let mut response = [0u8; 2];
    let received = fd.control_transfer(0xC0, 51, 0, 0, &mut response, 1000)?;
    if received < 2 {
        return Err(io::Error::new(
            io::ErrorKind::InvalidData,
            "Short AOA protocol response",
        ));
    }
    Ok(u16::from_le_bytes([response[0], response[1]]))
}

fn aoa_send_string(fd: &UsbFd, index: u16, value: &str) -> Result<(), io::Error> {
    let mut bytes = value.as_bytes().to_vec();
    bytes.push(0);
    // AOA SET_STRING carries the string ID in wIndex and wValue = 0.
    fd.control_transfer(0x40, 52, 0, index, &mut bytes, 1000)?;
    Ok(())
}

fn aoa_start(fd: &UsbFd) -> Result<(), io::Error> {
    fd.control_transfer(0x40, 53, 0, 0, &mut [], 1000)?;
    Ok(())
}

fn switch_to_accessory_mode(device: &UsbDeviceInfo) -> Result<(), String> {
    let fd = UsbFd::open(&device.devnode)?;
    let protocol = aoa_get_protocol(&fd).map_err(|_| {
        "This USB device does not support Android accessory mode. Use a data-capable USB cable and an Android phone running keyVault.".to_string()
    })?;
    if protocol < 1 {
        return Err("This Android device does not support USB accessory mode.".to_string());
    }
    aoa_send_string(&fd, 0, "keyVault").map_err(|_| "Failed to configure USB accessory mode.".to_string())?;
    aoa_send_string(&fd, 1, "keyVault USB Sync")
        .map_err(|_| "Failed to configure USB accessory mode.".to_string())?;
    aoa_send_string(&fd, 2, "Encrypted vault sync")
        .map_err(|_| "Failed to configure USB accessory mode.".to_string())?;
    aoa_send_string(&fd, 3, "1.0").map_err(|_| "Failed to configure USB accessory mode.".to_string())?;
    aoa_start(&fd).map_err(|_| {
        "The phone did not enter USB accessory mode. Unlock the phone, keep the cable connected, and try again."
            .to_string()
    })?;
    Ok(())
}

struct AccessoryEndpoints {
    interface: u32,
    in_endpoint: u8,
    out_endpoint: u8,
}

fn find_accessory_endpoints(fd: &UsbFd) -> Result<AccessoryEndpoints, String> {
    let mut descriptor = vec![0u8; 512];
    let received = fd
        .control_transfer(0x80, 6, 0x0200, 0, &mut descriptor, 2000)
        .map_err(|_| "Unable to read USB accessory configuration.".to_string())?;
    if received < 9 || descriptor[0] < 9 || descriptor[1] != 2 {
        return Err("Invalid USB accessory configuration descriptor.".to_string());
    }
    let total_length = u16::from_le_bytes([descriptor[2], descriptor[3]]) as usize;
    let limit = total_length.min(received).min(descriptor.len());
    let mut index = 0usize;
    let mut current_interface = 0u32;
    let mut in_aoa_interface = false;
    let mut aoa_in: Option<u8> = None;
    let mut aoa_out: Option<u8> = None;
    let mut fallback_in: Option<u8> = None;
    let mut fallback_out: Option<u8> = None;
    let mut fallback_interface = 0u32;

    while index + 2 <= limit {
        let length = descriptor[index] as usize;
        let descriptor_type = descriptor[index + 1];
        if length < 2 || index + length > limit {
            break;
        }
        if descriptor_type == 4 && length >= 9 {
            current_interface = descriptor[index + 2] as u32;
            let class = descriptor[index + 5];
            let subclass = descriptor[index + 6];
            in_aoa_interface = class == 0xFF && subclass == 0xFF;
        } else if descriptor_type == 5 && length >= 7 {
            let address = descriptor[index + 2];
            let attributes = descriptor[index + 3] & 0x03;
            if attributes == 2 {
                if in_aoa_interface {
                    if address & 0x80 != 0 {
                        aoa_in.get_or_insert(address);
                    } else {
                        aoa_out.get_or_insert(address);
                    }
                } else {
                    if address & 0x80 != 0 {
                        fallback_in.get_or_insert(address);
                    } else {
                        fallback_out.get_or_insert(address);
                        fallback_interface = current_interface;
                    }
                }
            }
        }
        index += length;
    }

    if let (Some(in_endpoint), Some(out_endpoint)) = (aoa_in, aoa_out) {
        // AOA accessory interface is interface 0 when present; locate it again from the
        // first interface descriptor if needed.
        let mut aoa_interface = 0u32;
        let mut index = 0usize;
        while index + 2 <= limit {
            let length = descriptor[index] as usize;
            if length < 2 || index + length > limit {
                break;
            }
            if descriptor[index + 1] == 4
                && length >= 9
                && descriptor[index + 5] == 0xFF
                && descriptor[index + 6] == 0xFF
            {
                aoa_interface = descriptor[index + 2] as u32;
                break;
            }
            index += length;
        }
        return Ok(AccessoryEndpoints {
            interface: aoa_interface,
            in_endpoint,
            out_endpoint,
        });
    }
    if let (Some(in_endpoint), Some(out_endpoint)) = (fallback_in, fallback_out) {
        return Ok(AccessoryEndpoints {
            interface: fallback_interface,
            in_endpoint,
            out_endpoint,
        });
    }
    Err("The Android accessory did not expose USB bulk endpoints.".to_string())
}

fn wait_for_accessory(timeout: Duration) -> Result<UsbDeviceInfo, String> {
    let deadline = Instant::now() + timeout;
    loop {
        check_cancelled()?;
        if let Some(found) = list_usb_devices().into_iter().find(is_accessory) {
            return Ok(found);
        }
        if Instant::now() >= deadline {
            return Err("Timed out waiting for the phone to switch to USB accessory mode.".to_string());
        }
        std::thread::sleep(Duration::from_millis(150));
    }
}

fn open_accessory() -> Result<(UsbFd, AccessoryEndpoints), String> {
    let accessory = if let Some(found) = list_usb_devices().into_iter().find(is_accessory) {
        found
    } else {
        let mut candidates: Vec<UsbDeviceInfo> = list_usb_devices()
            .into_iter()
            .filter(is_android_candidate)
            .collect();
        let android_like: Vec<UsbDeviceInfo> = candidates
            .iter()
            .filter(|device| device.android_like_interface)
            .cloned()
            .collect();
        if !android_like.is_empty() {
            candidates = android_like;
        }
        if candidates.is_empty() {
            return Err(
                "No USB Android device found. Connect your phone with a data-capable USB cable and try again."
                    .to_string(),
            );
        }
        let mut first_error: Option<String> = None;
        let mut switched = false;
        for candidate in candidates {
            match switch_to_accessory_mode(&candidate) {
                Ok(()) => {
                    switched = true;
                    break;
                }
                Err(message) => {
                    if first_error.is_none() {
                        first_error = Some(message);
                    }
                }
            }
        }
        if !switched {
            return Err(first_error.unwrap_or_else(|| {
                "The connected Android device could not enter USB accessory mode.".to_string()
            }));
        }
        wait_for_accessory(Duration::from_secs(8))?
    };

    let deadline = Instant::now() + Duration::from_secs(4);
    loop {
        check_cancelled()?;
        let last_error = match UsbFd::open(&accessory.devnode) {
            Ok(mut fd) => match find_accessory_endpoints(&fd) {
                Ok(endpoints) => match fd.claim_interface(endpoints.interface) {
                    Ok(()) => return Ok((fd, endpoints)),
                    Err(err) => err,
                },
                Err(err) => err,
            },
            Err(err) => err,
        };
        if Instant::now() >= deadline {
            return Err(last_error);
        }
        std::thread::sleep(Duration::from_millis(150));
    }
}

fn encode_frame(frame_type: u8, payload: &[u8], max_payload: usize) -> Result<Vec<u8>, String> {
    if payload.len() > max_payload || payload.len() > MAX_ENVELOPE_BYTES {
        return Err("USB sync payload exceeds the allowed size.".to_string());
    }
    let length = payload.len() as u32;
    let mut frame = Vec::with_capacity(FRAME_HEADER_LEN + payload.len());
    frame.extend_from_slice(&FRAME_MAGIC);
    frame.push(PROTOCOL_VERSION);
    frame.push(frame_type);
    frame.push(0);
    frame.push(0);
    frame.extend_from_slice(&length.to_be_bytes());
    frame.extend_from_slice(payload);
    Ok(frame)
}

fn payload_limit_for(frame_type: u8) -> Result<usize, String> {
    match frame_type {
        FRAME_HELLO => Ok(MAX_HELLO_BYTES),
        FRAME_ENVELOPE => Ok(MAX_ENVELOPE_BYTES),
        FRAME_ACK | FRAME_DONE => Ok(0),
        FRAME_ERROR => Ok(MAX_ERROR_BYTES),
        _ => Err("Unsupported USB sync frame type.".to_string()),
    }
}

fn write_exact(
    fd: &UsbFd,
    endpoint: u8,
    bytes: &[u8],
    timeout: Duration,
) -> Result<(), String> {
    let deadline = Instant::now() + timeout;
    let mut offset = 0usize;
    while offset < bytes.len() {
        check_cancelled()?;
        if Instant::now() >= deadline {
            return Err("USB transfer timed out.".to_string());
        }
        let end = (offset + 16_384).min(bytes.len());
        let mut chunk = bytes[offset..end].to_vec();
        let remaining = deadline.saturating_duration_since(Instant::now());
        let chunk_timeout = remaining.as_millis().clamp(1, 2000) as u32;
        match fd.bulk_transfer(endpoint, &mut chunk, chunk_timeout) {
            Ok(0) => return Err("USB connection closed during transfer.".to_string()),
            Ok(written) => offset += written,
            Err(err)
                if err.raw_os_error() == Some(libc::EINTR)
                    || err.raw_os_error() == Some(libc::EAGAIN)
                    || err.raw_os_error() == Some(libc::ETIMEDOUT) =>
            {
                continue;
            }
            Err(_) => return Err("USB transfer failed. Keep the phone connected and try again.".to_string()),
        }
    }
    Ok(())
}

struct FrameReader<'a> {
    fd: &'a UsbFd,
    endpoint: u8,
    buffer: Vec<u8>,
    start: usize,
}

impl<'a> FrameReader<'a> {
    fn new(fd: &'a UsbFd, endpoint: u8) -> Self {
        Self {
            fd,
            endpoint,
            buffer: Vec::new(),
            start: 0,
        }
    }

    fn read_exact(&mut self, output: &mut [u8], timeout: Duration) -> Result<(), String> {
        let deadline = Instant::now() + timeout;
        let mut offset = 0usize;
        while offset < output.len() {
            if self.start >= self.buffer.len() {
                check_cancelled()?;
                if Instant::now() >= deadline {
                    return Err(
                        "Timed out waiting for the phone. Open keyVault on the phone and confirm USB sync."
                            .to_string(),
                    );
                }
                let remaining = deadline.saturating_duration_since(Instant::now());
                let poll_timeout = remaining.as_millis().clamp(1, 400) as u32;
                // Always request a full bulk chunk from usbfs. Reading only the 12-byte
                // frame header can make Linux report EOVERFLOW when the phone writes the
                // header and payload as one USB transfer.
                let mut chunk = vec![0u8; 16_384];
                match self.fd.bulk_transfer(self.endpoint, &mut chunk, poll_timeout) {
                    Ok(0) => {
                        std::thread::sleep(Duration::from_millis(10));
                        continue;
                    }
                    Ok(received) => {
                        self.buffer.clear();
                        self.start = 0;
                        self.buffer.extend_from_slice(&chunk[..received]);
                    }
                    Err(err)
                        if err.raw_os_error() == Some(libc::ETIMEDOUT)
                            || err.raw_os_error() == Some(libc::EAGAIN)
                            || err.raw_os_error() == Some(libc::EINTR) =>
                    {
                        continue;
                    }
                    Err(_) => {
                        return Err(
                            "USB connection lost. Keep the phone connected and try again."
                                .to_string(),
                        )
                    }
                }
            }
            let available = self.buffer.len() - self.start;
            let take = available.min(output.len() - offset);
            output[offset..offset + take]
                .copy_from_slice(&self.buffer[self.start..self.start + take]);
            self.start += take;
            offset += take;
        }
        Ok(())
    }
}

fn send_frame(
    fd: &UsbFd,
    endpoints: &AccessoryEndpoints,
    frame_type: u8,
    payload: &[u8],
    max_payload: usize,
    timeout: Duration,
) -> Result<(), String> {
    let frame = encode_frame(frame_type, payload, max_payload)?;
    write_exact(fd, endpoints.out_endpoint, &frame, timeout)
}

fn read_frame(
    reader: &mut FrameReader<'_>,
    timeout: Duration,
) -> Result<(u8, Vec<u8>), String> {
    let mut header = [0u8; FRAME_HEADER_LEN];
    reader.read_exact(&mut header, timeout)?;
    if header[0..4] != FRAME_MAGIC {
        return Err("Unexpected USB sync data. Make sure the phone is running keyVault.".to_string());
    }
    if header[4] != PROTOCOL_VERSION {
        return Err("Unsupported USB sync protocol version. Update both devices.".to_string());
    }
    if header[6] != 0 || header[7] != 0 {
        return Err("Invalid USB sync frame header.".to_string());
    }
    let frame_type = header[5];
    let max_payload = payload_limit_for(frame_type)?;
    let length = u32::from_be_bytes([header[8], header[9], header[10], header[11]]) as usize;
    if length > max_payload {
        return Err("USB sync frame exceeds the allowed size.".to_string());
    }
    let mut payload = vec![0u8; length];
    if length > 0 {
        reader.read_exact(&mut payload, Duration::from_secs(25))?;
    }
    Ok((frame_type, payload))
}

fn parse_error_payload(payload: &[u8]) -> String {
    if let Ok(value) = serde_json::from_slice::<Value>(payload) {
        if let Some(message) = value.get("message").and_then(|item| item.as_str()) {
            if !message.trim().is_empty() {
                return message.trim().chars().take(200).collect();
            }
        }
    }
    "The phone rejected the USB sync request.".to_string()
}

fn read_expected(
    reader: &mut FrameReader<'_>,
    expected_type: u8,
    timeout: Duration,
) -> Result<Vec<u8>, String> {
    let (frame_type, payload) = read_frame(reader, timeout)?;
    if frame_type == FRAME_ERROR {
        return Err(parse_error_payload(&payload));
    }
    if frame_type != expected_type {
        return Err("Unexpected USB sync message from the phone.".to_string());
    }
    Ok(payload)
}

fn parse_hello(payload: &[u8]) -> Result<bool, String> {
    if payload.len() > MAX_HELLO_BYTES {
        return Err("USB sync hello message is too large.".to_string());
    }
    let value: Value = serde_json::from_slice(payload)
        .map_err(|_| "Invalid USB sync hello message.".to_string())?;
    let object = value
        .as_object()
        .ok_or_else(|| "Invalid USB sync hello message.".to_string())?;
    if object.len() != 3 {
        return Err("Invalid USB sync hello fields.".to_string());
    }
    if object.get("app").and_then(|item| item.as_str()) != Some("keyVault") {
        return Err("The connected device is not running keyVault.".to_string());
    }
    if object.get("protocol").and_then(|item| item.as_u64()) != Some(PROTOCOL_VERSION as u64) {
        return Err("Unsupported USB sync protocol version. Update both devices.".to_string());
    }
    object
        .get("hasVault")
        .and_then(|item| item.as_bool())
        .ok_or_else(|| "Invalid USB sync hello message.".to_string())
}

fn decode_base64_strict(value: &str) -> Option<Vec<u8>> {
    let bytes = value.as_bytes();
    if bytes.is_empty() || bytes.len() % 4 != 0 {
        return None;
    }
    let mut output = Vec::with_capacity(bytes.len() / 4 * 3);
    let mut index = 0usize;
    while index < bytes.len() {
        let chunk = &bytes[index..index + 4];
        let is_last = index + 4 == bytes.len();
        let mut values = [0u8; 4];
        let mut padding = 0usize;
        for (position, byte) in chunk.iter().copied().enumerate() {
            if byte == b'=' {
                if position < 2 || !is_last {
                    return None;
                }
                padding += 1;
                values[position] = 0;
                continue;
            }
            if padding > 0 {
                return None;
            }
            values[position] = match byte {
                b'A'..=b'Z' => byte - b'A',
                b'a'..=b'z' => byte - b'a' + 26,
                b'0'..=b'9' => byte - b'0' + 52,
                b'+' => 62,
                b'/' => 63,
                _ => return None,
            };
        }
        if padding > 2 {
            return None;
        }
        if padding == 2 && values[1] & 0x0F != 0 {
            return None;
        }
        if padding == 1 && values[2] & 0x03 != 0 {
            return None;
        }
        output.push((values[0] << 2) | (values[1] >> 4));
        if padding < 2 {
            output.push((values[1] << 4) | (values[2] >> 2));
        }
        if padding < 1 {
            output.push((values[2] << 6) | values[3]);
        }
        index += 4;
    }
    Some(output)
}

fn is_non_negative_integer(value: &Value) -> Option<u64> {
    match value {
        Value::Number(number) => number.as_u64(),
        _ => None,
    }
}

fn validate_envelope_json(payload: &[u8]) -> Result<String, String> {
    if payload.is_empty() || payload.len() > MAX_ENVELOPE_BYTES {
        return Err("Incoming vault envelope exceeds the 5 MB limit.".to_string());
    }
    let text = std::str::from_utf8(payload)
        .map_err(|_| "Incoming vault envelope is not valid UTF-8.".to_string())?;
    let value: Value = serde_json::from_str(text)
        .map_err(|_| "Incoming vault envelope is not valid JSON.".to_string())?;
    let object = value
        .as_object()
        .ok_or_else(|| "Incoming vault envelope is not a JSON object.".to_string())?;
    if is_non_negative_integer(object.get("version").unwrap_or(&Value::Null)) != Some(1) {
        return Err("Unsupported vault envelope version.".to_string());
    }
    let kdf = object
        .get("kdf")
        .and_then(|item| item.as_object())
        .ok_or_else(|| "Incoming vault envelope is missing KDF parameters.".to_string())?;
    if kdf.get("algorithm").and_then(|item| item.as_str()) != Some("PBKDF2")
        || kdf.get("hash").and_then(|item| item.as_str()) != Some("SHA-256")
    {
        return Err("Unsupported vault envelope KDF.".to_string());
    }
    let iterations = kdf
        .get("iterations")
        .and_then(is_non_negative_integer)
        .ok_or_else(|| "Invalid vault envelope KDF iteration count.".to_string())?;
    if !(MIN_KDF_ITERATIONS..=MAX_KDF_ITERATIONS).contains(&iterations) {
        return Err("Vault envelope KDF iteration count is out of bounds.".to_string());
    }
    let salt = kdf
        .get("saltBase64")
        .and_then(|item| item.as_str())
        .ok_or_else(|| "Invalid vault envelope salt.".to_string())?;
    let salt_bytes = decode_base64_strict(salt)
        .ok_or_else(|| "Invalid vault envelope salt encoding.".to_string())?;
    if salt_bytes.is_empty() || salt_bytes.len() > 64 {
        return Err("Invalid vault envelope salt length.".to_string());
    }
    let cipher = object
        .get("cipher")
        .and_then(|item| item.as_object())
        .ok_or_else(|| "Incoming vault envelope is missing cipher parameters.".to_string())?;
    if cipher.get("algorithm").and_then(|item| item.as_str()) != Some("AES-GCM") {
        return Err("Unsupported vault envelope cipher.".to_string());
    }
    let iv = cipher
        .get("ivBase64")
        .and_then(|item| item.as_str())
        .ok_or_else(|| "Invalid vault envelope IV.".to_string())?;
    let iv_bytes = decode_base64_strict(iv)
        .ok_or_else(|| "Invalid vault envelope IV encoding.".to_string())?;
    if iv_bytes.len() != 12 {
        return Err("Invalid vault envelope IV length.".to_string());
    }
    let ciphertext = cipher
        .get("ciphertextBase64")
        .and_then(|item| item.as_str())
        .ok_or_else(|| "Invalid vault envelope ciphertext.".to_string())?;
    let ciphertext_bytes = decode_base64_strict(ciphertext)
        .ok_or_else(|| "Invalid vault envelope ciphertext encoding.".to_string())?;
    if ciphertext_bytes.is_empty() {
        return Err("Invalid vault envelope ciphertext.".to_string());
    }
    let security = object
        .get("securityState")
        .and_then(|item| item.as_object())
        .ok_or_else(|| "Incoming vault envelope is missing security state.".to_string())?;
    let failed_attempts = security
        .get("failedAttempts")
        .and_then(is_non_negative_integer)
        .ok_or_else(|| "Invalid vault envelope security state.".to_string())?;
    if failed_attempts > 1_000_000 {
        return Err("Invalid vault envelope security state.".to_string());
    }
    let max_attempts = security
        .get("maxAttempts")
        .and_then(is_non_negative_integer)
        .ok_or_else(|| "Invalid vault envelope security policy.".to_string())?;
    if !(1..=100).contains(&max_attempts) {
        return Err("Invalid vault envelope security policy.".to_string());
    }
    let auto_lock_minutes = security
        .get("autoLockMinutes")
        .and_then(is_non_negative_integer)
        .ok_or_else(|| "Invalid vault envelope security policy.".to_string())?;
    if !(1..=120).contains(&auto_lock_minutes) {
        return Err("Invalid vault envelope security policy.".to_string());
    }
    let locked_until = security.get("lockedUntilTimestamp");
    match locked_until {
        None | Some(Value::Null) => {}
        Some(Value::Number(number)) => {
            let valid = number.as_u64().is_some()
                || number
                    .as_f64()
                    .map(|value| value.is_finite() && value >= 0.0)
                    .unwrap_or(false);
            if !valid {
                return Err("Invalid vault envelope lock timestamp.".to_string());
            }
        }
        _ => return Err("Invalid vault envelope lock timestamp.".to_string()),
    }
    Ok(text.to_string())
}

fn read_or_error(
    reader: &mut FrameReader<'_>,
    expected_type: u8,
    timeout: Duration,
) -> Result<Vec<u8>, String> {
    read_expected(reader, expected_type, timeout)
}

fn send_error_best_effort(fd: &UsbFd, endpoints: &AccessoryEndpoints, message: &str) {
    let payload = json!({"message": message}).to_string();
    let bytes = payload.as_bytes();
    let truncated = &bytes[..bytes.len().min(MAX_ERROR_BYTES)];
    let _ = send_frame(
        fd,
        endpoints,
        FRAME_ERROR,
        truncated,
        MAX_ERROR_BYTES,
        Duration::from_secs(2),
    );
}

fn run_protocol(
    fd: &UsbFd,
    endpoints: &AccessoryEndpoints,
    has_vault: bool,
    envelope_payload: Option<&[u8]>,
) -> Result<Option<String>, String> {
    let mut reader = FrameReader::new(fd, endpoints.in_endpoint);
    // Wait for the phone to confirm the session before writing anything. This
    // avoids the host blocking on a bulk OUT transfer while the app is closed
    // or waiting for the user to approve the sync.
    let phone_hello = read_or_error(&mut reader, FRAME_HELLO, Duration::from_secs(60))?;
    let phone_has_vault = parse_hello(&phone_hello)?;

    let hello = json!({
        "app": "keyVault",
        "protocol": PROTOCOL_VERSION,
        "hasVault": has_vault,
    })
    .to_string();
    send_frame(
        fd,
        endpoints,
        FRAME_HELLO,
        hello.as_bytes(),
        MAX_HELLO_BYTES,
        Duration::from_secs(10),
    )?;

    if has_vault {
        let payload = envelope_payload.ok_or_else(|| "Local vault envelope is missing.".to_string())?;
        send_frame(
            fd,
            endpoints,
            FRAME_ENVELOPE,
            payload,
            MAX_ENVELOPE_BYTES,
            Duration::from_secs(30),
        )?;
        read_or_error(&mut reader, FRAME_ACK, Duration::from_secs(30))?;
    }

    let mut remote_envelope = None;
    if phone_has_vault {
        let payload = read_or_error(&mut reader, FRAME_ENVELOPE, Duration::from_secs(30))?;
        remote_envelope = Some(validate_envelope_json(&payload)?);
        send_frame(
            fd,
            endpoints,
            FRAME_ACK,
            &[],
            0,
            Duration::from_secs(10),
        )?;
    }

    send_frame(
        fd,
        endpoints,
        FRAME_DONE,
        &[],
        0,
        Duration::from_secs(10),
    )?;
    read_or_error(&mut reader, FRAME_DONE, Duration::from_secs(15))?;
    Ok(remote_envelope)
}

fn exchange_blocking(has_vault: bool, envelope_json: Option<String>) -> Result<Value, String> {
    let envelope_payload = if has_vault {
        let raw = envelope_json.ok_or_else(|| "Local vault envelope is missing.".to_string())?;
        let validated = validate_envelope_json(raw.as_bytes())?;
        Some(validated.into_bytes())
    } else {
        None
    };

    let (fd, endpoints) = open_accessory()?;
    let result = run_protocol(&fd, &endpoints, has_vault, envelope_payload.as_deref());
    if let Err(ref message) = result {
        if !CANCEL_REQUESTED.load(Ordering::SeqCst) {
            send_error_best_effort(&fd, &endpoints, message);
        }
    }
    let remote_envelope = result?;
    Ok(json!({
        "remoteHasVault": remote_envelope.is_some(),
        "remoteEnvelopeJson": remote_envelope,
    }))
}

#[tauri::command]
pub async fn usb_sync_exchange(
    has_vault: bool,
    envelope_json: Option<String>,
) -> Result<Value, String> {
    CANCEL_REQUESTED.store(false, Ordering::SeqCst);
    let task = tauri::async_runtime::spawn_blocking(move || {
        exchange_blocking(has_vault, envelope_json)
    });
    task.await
        .map_err(|_| "USB sync task failed to start.".to_string())?
}

#[tauri::command]
pub fn usb_sync_cancel() {
    CANCEL_REQUESTED.store(true, Ordering::SeqCst);
}
