import AVFoundation
import SwiftRs
import Tauri
import UIKit
import WebKit

private let errorNotAvailable = "The torch is not available on this device"

class LevelArgs: Decodable {
  let level: Double
}

class TorchPlugin: Plugin {
  // The back camera, whose flash unit is the torch. Locking it for configuration also works while a
  // capture session (e.g. the barcode scanner) is running on it.
  private func torchDevice() -> AVCaptureDevice? {
    let device =
      AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back)
      ?? AVCaptureDevice.default(for: .video)
    guard let device = device, device.hasTorch, device.isTorchModeSupported(.on) else { return nil }
    return device
  }

  /// Turns the torch on at `level` (`0 < level <= 1`, `nil` for the brightest available level) or
  /// off. Rejects `invoke` and returns false on failure.
  private func setTorch(_ invoke: Invoke, enabled: Bool, level: Double? = nil) -> Bool {
    let action = level != nil ? "set the torch level" : enabled ? "enable the torch" : "disable the torch"
    guard let device = torchDevice() else {
      invoke.reject(errorNotAvailable)
      return false
    }
    // false while the device is overheating, among others
    guard device.isTorchAvailable else {
      invoke.reject("Failed to \(action): the torch is temporarily unavailable")
      return false
    }
    do {
      try device.lockForConfiguration()
      defer { device.unlockForConfiguration() }
      if enabled {
        let torchLevel =
          level.map { $0 >= 1 ? AVCaptureDevice.maxAvailableTorchLevel : Float($0) }
          ?? AVCaptureDevice.maxAvailableTorchLevel
        try device.setTorchModeOn(level: torchLevel)
      } else {
        device.torchMode = .off
      }
      return true
    } catch {
      invoke.reject("Failed to \(action): \(error.localizedDescription)")
      return false
    }
  }

  @objc public func enable(_ invoke: Invoke) {
    if setTorch(invoke, enabled: true) {
      invoke.resolve()
    }
  }

  @objc public func disable(_ invoke: Invoke) {
    if setTorch(invoke, enabled: false) {
      invoke.resolve()
    }
  }

  @objc public func toggle(_ invoke: Invoke) {
    let enabled = !(torchDevice()?.isTorchActive ?? false)
    if setTorch(invoke, enabled: enabled) {
      invoke.resolve(["enabled": enabled])
    }
  }

  @objc public func isAvailable(_ invoke: Invoke) {
    invoke.resolve(["available": torchDevice() != nil])
  }

  @objc public func isEnabled(_ invoke: Invoke) {
    invoke.resolve(["enabled": torchDevice()?.isTorchActive ?? false])
  }

  @objc public func setLevel(_ invoke: Invoke) throws {
    let level = try invoke.parseArgs(LevelArgs.self).level
    guard level > 0 && level <= 1 else {
      invoke.reject("The torch level must be greater than 0 and at most 1, got \(level)")
      return
    }
    if setTorch(invoke, enabled: true, level: level) {
      invoke.resolve()
    }
  }

  @objc public func getLevel(_ invoke: Invoke) {
    guard let device = torchDevice() else {
      invoke.resolve(["level": NSNull()])
      return
    }
    invoke.resolve(["level": device.isTorchActive ? Double(device.torchLevel) : 0])
  }

  @objc public func isLevelSupported(_ invoke: Invoke) {
    invoke.resolve(["supported": torchDevice() != nil])
  }
}

@_cdecl("init_plugin_torch")
public func initPlugin() -> Plugin {
  return TorchPlugin()
}
