import CoreLocation
import GoogleMaps
import SwiftUI

/// Gatubilden från Google Street View, med nissen inritad där han är på tomten. Samma regler som i Android-appen.
///
/// Varje gång gatubilden öppnas kostar det pengar hos Google, så den kan öppnas högst `perDay` gånger per dygn.
/// Googles metadatatjänst (gratis) ger var kameran närmast tomten stod, så att appen vet om nissen syns från vägen.
/// Nyckeln (GMSApiKey i Info.plist) läggs in vid bygget; saknas den finns ingen gatubild i appen.
enum StreetView {
    static let perDay = 2
    private static let cameraHeight = 2.5
    private static let nisseHeight = 0.9

    static var apiKey: String {
        let k = (Bundle.main.object(forInfoDictionaryKey: "GMSApiKey") as? String ?? "").trimmingCharacters(in: .whitespaces)
        return k.hasPrefix("$(") ? "" : k
    }
    static var enabled: Bool { !apiKey.isEmpty }

    static func start() { if enabled { GMSServices.provideAPIKey(apiKey) } }

    /// Var Googles kamera närmast tomten stod, eller nil om det inte finns någon gatubild inom 150 meter.
    static func nearestCamera(_ plot: Plot) async -> CLLocationCoordinate2D? {
        guard enabled, var c = URLComponents(string: "https://maps.googleapis.com/maps/api/streetview/metadata") else { return nil }
        c.queryItems = [
            URLQueryItem(name: "location", value: "\(plot.lat),\(plot.lon)"),
            URLQueryItem(name: "radius", value: String(searchRadius)),
            URLQueryItem(name: "source", value: "outdoor"),
            URLQueryItem(name: "key", value: apiKey),
        ]
        guard let url = c.url else { return nil }
        var req = URLRequest(url: url)
        req.timeoutInterval = 10
        // Nyckeln är låst till appen: Google kontrollerar bundle-id
        req.setValue(Bundle.main.bundleIdentifier, forHTTPHeaderField: "X-Ios-Bundle-Identifier")
        guard let (data, _) = try? await URLSession.shared.data(for: req),
              let j = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              j["status"] as? String == "OK", let loc = j["location"] as? [String: Double],
              let lat = loc["lat"], let lng = loc["lng"] else { return nil }
        return CLLocationCoordinate2D(latitude: lat, longitude: lng)
    }

    // MARK: Geometri

    private static func meters(_ from: CLLocationCoordinate2D, _ to: CLLocationCoordinate2D) -> (x: Double, y: Double) {
        ((to.longitude - from.longitude) * 111_320 * cos(from.latitude * .pi / 180), (to.latitude - from.latitude) * 111_320)
    }

    private static func bearing(_ v: (x: Double, y: Double)) -> Double {
        (atan2(v.x, v.y) * 180 / .pi + 360).truncatingRemainder(dividingBy: 360)
    }

    private static func angleDiff(_ a: Double, _ b: Double) -> Double {
        abs((a - b + 540).truncatingRemainder(dividingBy: 360) - 180)
    }

    static func bearingToPlot(_ cam: CLLocationCoordinate2D, _ plot: Plot) -> Double { bearing(meters(cam, plot.center)) }

    /// Nissen syns om han är närmare kameran än tomtens mitt och inte mer än 40 grader åt sidan.
    /// Hur långt från tomtens mitt Googles bild får vara tagen (samma när bilden söks och när den öppnas).
    static let searchRadius = 150

    /// Nissen tittar ut mot vägen i 2 minuter var 7:e minut; han går dit och tillbaka på 20 sekunder.
    private static let visitPeriod = 7 * 60.0, visitLength = 2 * 60.0, visitWalk = 20.0

    /// 0 = på sin vanliga runda, 1 = framme vid vägen, däremellan på väg dit eller tillbaka.
    static func visitWeight(_ now: Date) -> Double {
        let ms = (now.timeIntervalSince1970 * 1000).rounded(.down)
        let t = (ms.truncatingRemainder(dividingBy: visitPeriod * 1000) + visitPeriod * 1000)
            .truncatingRemainder(dividingBy: visitPeriod * 1000) / 1000
        if t >= visitLength { return 0 }
        let f = t < visitWalk ? t / visitWalk : t > visitLength - visitWalk ? (visitLength - t) / visitWalk : 1
        return f * f * (3 - 2 * f)
    }

    /// Hela minuter tills nästa besök vid vägen börjar, eller 0 om han redan är på väg dit eller tillbaka.
    static func minutesToVisit(_ now: Date) -> Int {
        let p = visitPeriod * 1000
        let ms = (now.timeIntervalSince1970 * 1000).rounded(.down)
        let t = (ms.truncatingRemainder(dividingBy: p) + p).truncatingRemainder(dividingBy: p) / 1000
        if t < visitWalk { return 0 }
        return Int(((visitPeriod - t) / 60).rounded(.up))
    }

    /// Platsen där nissen tittar ut: 60 % av radien från mitten mot kameran på vägen,
    /// men alltid minst 5 meter framför kameran (om fotot är taget nära eller inne på tomten).
    private static func frontSpot(_ cam: CLLocationCoordinate2D, _ plot: Plot) -> NisseWalk.Spot {
        let p = meters(cam, plot.center), d = hypot(p.x, p.y)
        if d < 1 { return NisseWalk.Spot(x: 0, y: 0) }
        let s = max(0, min(0.6 * plot.radius, d - 5)) / plot.radius
        return NisseWalk.Spot(x: -p.x / d * s, y: -p.y / d * s)
    }

    /// Om nissen syns i gatubilden: framme vid vägen under ett besök, eller på framsidan av huset.
    static func visible(_ cam: CLLocationCoordinate2D, _ plot: Plot, _ spot: NisseWalk.Spot, _ now: Date) -> Bool {
        visitWeight(now) >= 1 || nisseInFront(cam, plot, spot)
    }

    /// Var nissen är, med besöken vid vägen när det finns en gatubild.
    static func position(_ seed: Int32, _ now: Date, _ cam: CLLocationCoordinate2D?, _ plot: Plot?) -> NisseWalk.Spot {
        let base = NisseWalk.position(seed, now)
        guard let cam, let plot else { return base }
        let w = visitWeight(now)
        guard w > 0 else { return base }
        let f = frontSpot(cam, plot)
        return NisseWalk.Spot(x: base.x + (f.x - base.x) * w, y: base.y + (f.y - base.y) * w)
    }

    static func nisseInFront(_ cam: CLLocationCoordinate2D, _ plot: Plot, _ spot: NisseWalk.Spot) -> Bool {
        let n = meters(cam, plot.coordinate(spot)), p = meters(cam, plot.center)
        let dn = hypot(n.x, n.y), dp = hypot(p.x, p.y)
        return dn < dp - 0.15 * plot.radius && dn > 2 && angleDiff(bearing(n), bearing(p)) < 40
    }

    /// Riktningen till nissen: bäring, och lutning (grader) ner till fötterna och till luvan.
    static func look(_ cam: CLLocationCoordinate2D, _ plot: Plot, _ spot: NisseWalk.Spot) -> (bearing: Double, feet: Double, head: Double) {
        let v = meters(cam, plot.coordinate(spot))
        let d = max(1.5, hypot(v.x, v.y))
        return (bearing(v), atan(-cameraHeight / d) * 180 / .pi, atan((nisseHeight - cameraHeight) / d) * 180 / .pi)
    }

    // MARK: Högst två per dygn

    private static var today: String {
        let f = DateFormatter(); f.dateFormat = "yyyy-MM-dd"; return f.string(from: Date())
    }

    static var leftToday: Int {
        let d = UserDefaults.standard
        let used = d.string(forKey: "gatubild.dag") == today ? d.integer(forKey: "gatubild.antal") : 0
        return max(0, perDay - used)
    }

    static func countOne() {
        let d = UserDefaults.standard
        let used = perDay - leftToday
        d.set(today, forKey: "gatubild.dag")
        d.set(used + 1, forKey: "gatubild.antal")
    }
}

/// Googles gatubild som SwiftUI-vy. Rapporterar var kameran står och när den vrids.
struct PanoramaView: UIViewRepresentable {
    let plot: Plot
    @Binding var camera: CLLocationCoordinate2D?
    @Binding var missing: Bool
    let onMove: (GMSPanoramaView) -> Void

    func makeCoordinator() -> Coordinator { Coordinator(self) }

    func makeUIView(context: Context) -> GMSPanoramaView {
        let v = GMSPanoramaView(frame: .zero)
        v.delegate = context.coordinator
        v.streetNamesHidden = true
        v.navigationLinksHidden = true
        v.navigationGestures = false
        v.moveNearCoordinate(plot.center, radius: UInt(StreetView.searchRadius), source: .outside)
        return v
    }

    func updateUIView(_ v: GMSPanoramaView, context: Context) { context.coordinator.parent = self }

    final class Coordinator: NSObject, GMSPanoramaViewDelegate {
        var parent: PanoramaView
        init(_ p: PanoramaView) { parent = p }

        func panoramaView(_ view: GMSPanoramaView, didMoveTo panorama: GMSPanorama?) {
            guard let panorama else { parent.missing = true; return }
            parent.camera = panorama.coordinate
            // Titta mot tomtens mitt
            view.camera = GMSPanoramaCamera(heading: StreetView.bearingToPlot(panorama.coordinate, parent.plot), pitch: -4, zoom: 1)
            parent.onMove(view)
        }

        func panoramaView(_ view: GMSPanoramaView, error: Error, onMoveNearCoordinate coordinate: CLLocationCoordinate2D) {
            parent.missing = true
        }

        func panoramaView(_ view: GMSPanoramaView, didMove camera: GMSPanoramaCamera) { parent.onMove(view) }
    }
}

/// Gatubilden med nissen.
struct StreetViewScreen: View {
    let plot: Plot
    let seed: Int32
    let onClose: () -> Void
    @State private var camera: CLLocationCoordinate2D?
    @State private var missing = false
    @State private var pano: GMSPanoramaView?
    @State private var tick = 0

    var body: some View {
        TimelineView(.periodic(from: .now, by: 1)) { ctx in
            let spot = StreetView.position(seed, ctx.date, camera, plot)
            let front = camera.map { StreetView.visible($0, plot, spot, ctx.date) || spot.dist > 1.0 } ?? false
            let place = front ? placement(spot) : nil
            ZStack(alignment: .topLeading) {
                // Gatubilden och nissen i samma koordinater (hela skärmen)
                ZStack(alignment: .topLeading) {
                    PanoramaView(plot: plot, camera: $camera, missing: $missing) { v in pano = v; tick += 1 }
                    if let place {
                        TomteView()
                            .frame(width: place.height * 0.87, height: place.height)
                            .position(x: place.feet.x, y: place.feet.y - place.height / 2)
                            .allowsHitTesting(false)
                    }
                }
                .ignoresSafeArea()
                HStack(alignment: .top) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(LocalizedStringKey(statusKey(spot: spot, date: ctx.date, front: front, visible: place != nil))).font(.headline)
                        Text("pretend").font(.footnote).foregroundStyle(.secondary)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, 16).padding(.vertical, 12)
                    .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 14))
                    Button(action: onClose) { Image(systemName: "xmark").padding(12) }
                        .background(.regularMaterial, in: Circle())
                }
                .padding(12)
                // Tydlig knapp längst ner för att stänga
                VStack {
                    Spacer()
                    Button(action: onClose) {
                        Label("sv_close", systemImage: "chevron.left").font(.headline)
                            .frame(maxWidth: .infinity).padding(.vertical, 14)
                    }
                    .buttonStyle(.borderedProminent)
                    .padding(12)
                }
            }
            // Har nissen gått tillbaka stängs gatubilden av sig själv efter några sekunder
            .task(id: camera != nil && !missing && !front) {
                guard camera != nil, !missing, !front else { return }
                try? await Task.sleep(for: .seconds(6))
                if !Task.isCancelled { onClose() }
            }
        }
    }

    private func statusKey(spot: NisseWalk.Spot, date: Date, front: Bool, visible: Bool) -> String {
        if missing { return "sv_none" }
        if camera == nil { return "sv_button" }
        if !front { return "sv_gone" }
        if !visible { return "sv_out_of_view" }
        switch NisseWalk.state(seed, date) {
        case .walking: return "status_walking"
        case .resting: return "status_resting"
        case .outside: return "status_outside"
        case .sleeping: return "status_sleeping"
        }
    }

    /// Var nissens fötter hamnar på skärmen och hur hög han blir, eller nil om han inte syns i bilden.
    private func placement(_ spot: NisseWalk.Spot) -> (feet: CGPoint, height: CGFloat)? {
        _ = tick
        guard let pano, let cam = camera else { return nil }
        let l = StreetView.look(cam, plot, spot)
        // Bakom kameran eller långt åt sidan: inte i bilden
        let fov = 90.0 / pow(2, Double(pano.camera.zoom) - 1)
        let side = abs((l.bearing - pano.camera.orientation.heading + 540).truncatingRemainder(dividingBy: 360) - 180)
        guard side < fov / 2 + 5 else { return nil }
        let feet = pano.point(for: GMSOrientation(heading: l.bearing, pitch: l.feet))
        let head = pano.point(for: GMSOrientation(heading: l.bearing, pitch: l.head))
        let h = max(6, feet.y - head.y)
        guard pano.bounds.insetBy(dx: -h, dy: -h).contains(feet) else { return nil }
        return (feet, h)
    }
}
