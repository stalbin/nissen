import CoreLocation
import MapKit
import SwiftUI

@main
struct NissenApp: App {
    @AppStorage("lang") private var lang = ""

    init() { AppLanguage.apply(); StreetView.start() }

    var body: some Scene {
        // id(lang) bygger om alla vyer när språket byts, så att texterna laddas på nytt
        WindowGroup { ContentView().id(lang).environment(\.locale, AppLanguage.locale) }
    }
}

/// Tomten: mittpunkt och radie i meter. Sparas bara i telefonen.
struct Plot: Equatable, Hashable {
    var lat: Double
    var lon: Double
    var radius: Double

    static let minRadius = 10.0
    static let maxRadius = 150.0
    static let defaultRadius = 30.0

    var center: CLLocationCoordinate2D { CLLocationCoordinate2D(latitude: lat, longitude: lon) }

    /// Telefonens position i nissens koordinater (bråkdelar av radien).
    func spot(_ c: CLLocationCoordinate2D) -> NisseWalk.Spot {
        NisseWalk.Spot(x: (c.longitude - lon) * 111_320 * cos(lat * .pi / 180) / radius, y: (c.latitude - lat) * 111_320 / radius)
    }

    /// Omvandlar en punkt i nissens koordinater (bråkdelar av radien) till en kartpunkt.
    func coordinate(_ s: NisseWalk.Spot) -> CLLocationCoordinate2D {
        CLLocationCoordinate2D(
            latitude: lat + s.y * radius / 111_320,
            longitude: lon + s.x * radius / (111_320 * cos(lat * .pi / 180))
        )
    }
}

/// Inställningarna, sparade i UserDefaults.
enum Settings {
    private static let d = UserDefaults.standard

    static var seed: Int32 {
        if d.object(forKey: "seed") == nil { d.set(Int(Int32.random(in: .min ... .max)), forKey: "seed") }
        return Int32(truncatingIfNeeded: d.integer(forKey: "seed"))
    }

    static var plot: Plot? {
        get {
            guard d.object(forKey: "lat") != nil else { return nil }
            let r = d.double(forKey: "radius")
            return Plot(lat: d.double(forKey: "lat"), lon: d.double(forKey: "lon"), radius: r > 0 ? r : Plot.defaultRadius)
        }
        set {
            if let p = newValue {
                d.set(p.lat, forKey: "lat"); d.set(p.lon, forKey: "lon"); d.set(p.radius, forKey: "radius")
            } else {
                d.removeObject(forKey: "lat"); d.removeObject(forKey: "lon")
            }
        }
    }

    /// Om välkomstrutan har visats.
    static var welcomed: Bool {
        get { d.bool(forKey: "welcomed") }
        set { d.set(newValue, forKey: "welcomed") }
    }

    static var showTrail: Bool {
        get { d.object(forKey: "trail") == nil ? true : d.bool(forKey: "trail") }
        set { d.set(newValue, forKey: "trail") }
    }
}

/// Hämtar telefonens position en gång. Den används bara för att lägga tomten rätt och lämnar aldrig telefonen.
@MainActor
final class LocationProvider: NSObject, ObservableObject, CLLocationManagerDelegate {
    @Published var location: CLLocation?
    /// Löpande position medan appen syns (för telefonens prick och jakten)
    @Published var live: CLLocation?
    @Published var failed = false
    private let manager = CLLocationManager()
    private var wanted = false

    override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyBest
    }

    /// Börjar följa telefonens position (frågar om lov första gången).
    func startLive() {
        switch manager.authorizationStatus {
        case .notDetermined: manager.requestWhenInUseAuthorization()
        case .authorizedWhenInUse, .authorizedAlways: manager.startUpdatingLocation()
        default: break
        }
    }

    func stopLive() { manager.stopUpdatingLocation() }

    var allowed: Bool { [.authorizedWhenInUse, .authorizedAlways].contains(manager.authorizationStatus) }

    func request() {
        failed = false
        wanted = true
        switch manager.authorizationStatus {
        case .notDetermined: manager.requestWhenInUseAuthorization()
        case .denied, .restricted: failed = true; wanted = false
        default: manager.requestLocation()
        }
    }

    nonisolated func locationManagerDidChangeAuthorization(_ m: CLLocationManager) {
        Task { @MainActor in
            if [.authorizedWhenInUse, .authorizedAlways].contains(m.authorizationStatus) { m.startUpdatingLocation() }
            guard wanted else { return }
            switch m.authorizationStatus {
            case .authorizedWhenInUse, .authorizedAlways: m.requestLocation()
            case .denied, .restricted: failed = true; wanted = false
            default: break
            }
        }
    }

    nonisolated func locationManager(_ m: CLLocationManager, didUpdateLocations locs: [CLLocation]) {
        Task { @MainActor in
            guard let l = locs.last else { return }
            live = l
            if wanted { wanted = false; location = l }
        }
    }

    nonisolated func locationManager(_ m: CLLocationManager, didFailWithError error: Error) {
        Task { @MainActor in
            // Tillfälliga fel under den löpande uppföljningen räknas inte; bara när en position efterfrågats
            guard wanted else { return }
            wanted = false
            failed = true
        }
    }
}
