import CoreMotion
import Foundation

/// Wraps `CMMotionManager` at 100 Hz (gravity-compensated `userAcceleration` + `rotationRate`).
/// Converts CoreMotion's `g` units to `m/s²` before feeding `FingerTapSignalProcessor`.
final class MotionSensorController {
    private let motionManager = CMMotionManager()
    private let queue: OperationQueue = {
        let q = OperationQueue()
        q.name = "com.prayerwatch.motion"
        q.maxConcurrentOperationCount = 1
        return q
    }()

    private var processor: FingerTapSignalProcessor
    private var onTapDetected: () -> Void
    private var isListening = false

    // Also collects short motion stats for SleepWakeService when armed.
    private(set) var recentAccelSamples: [Float] = []

    init(initialSensitivityLevel: Int, onTapDetected: @escaping () -> Void) {
        self.processor = FingerTapSignalProcessor(sensitivityLevel: initialSensitivityLevel)
        self.onTapDetected = onTapDetected
    }

    func setSensitivity(_ level: Int) {
        queue.addOperation { [weak self] in
            self?.processor.setSensitivity(level)
        }
    }

    func setMinDebounceMs(_ ms: Int64) {
        queue.addOperation { [weak self] in
            self?.processor.setMinDebounceMs(ms)
        }
    }

    func suppress(forMs durationMs: Int64) {
        processor.suppress(forMs: durationMs)
    }

    @discardableResult
    func start() -> Bool {
        if isListening { return true }
        guard motionManager.isDeviceMotionAvailable else { return false }

        processor.reset()
        recentAccelSamples.removeAll()
        motionManager.deviceMotionUpdateInterval = 0.01 // 100 Hz

        motionManager.startDeviceMotionUpdates(to: queue) { [weak self] motion, _ in
            guard let self, let motion else { return }
            let tsMs = Int64(motion.timestamp * 1000.0)

            let rot = motion.rotationRate
            self.processor.onGyroSample(
                gx: Float(rot.x),
                gy: Float(rot.y),
                gz: Float(rot.z),
                timestampMs: tsMs
            )

            let g = FingerTapSignalProcessor.gToMetersPerSecondSquared
            let ua = motion.userAcceleration
            let ax = Float(ua.x) * g
            let ay = Float(ua.y) * g
            let az = Float(ua.z) * g

            let mag = (ax * ax + ay * ay + az * az).squareRoot()
            self.recentAccelSamples.append(mag)
            if self.recentAccelSamples.count > 400 {
                self.recentAccelSamples.removeFirst(self.recentAccelSamples.count - 400)
            }

            if self.processor.onSample(ax: ax, ay: ay, az: az, timestampMs: tsMs) {
                DispatchQueue.main.async {
                    self.onTapDetected()
                }
            }
        }
        isListening = true
        return true
    }

    func stop() {
        guard isListening else { return }
        motionManager.stopDeviceMotionUpdates()
        isListening = false
    }
}
