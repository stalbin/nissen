import MapKit
import SwiftUI

struct ContentView: View {
    @StateObject private var store = Store()

    var body: some View {
        if store.phase == .locked { LockedView(store: store) } else { NissenView(store: store) }
    }
}

/// Skärmbilder till App Store: appen startas med `-demo <läge>` (map, close, aerial, hunt, guide).
/// Startargumentet hamnar i UserDefaults och används bara av arbetsflödet för skärmbilder.
private let demo = UserDefaults.standard.string(forKey: "demo")

struct NissenView: View {
    @ObservedObject var store: Store
    @StateObject private var locator = LocationProvider()
    @State private var streetCamera: CLLocationCoordinate2D?
    @State private var streetOpen = false
    @State private var chase: Chase?
    @State private var closeUp = demo == "close"
    @State private var aerial = demo == "aerial" || demo == "close"
    // Nissedockan: föräldern märker ut var den är gömd, barnen letar med varmt och kallt
    @State private var doll: CLLocationCoordinate2D? = DollHunt.spot.map { CLLocationCoordinate2D(latitude: $0.0, longitude: $0.1) }
    @State private var parentMode = false
    @State private var dollTracker = DollHunt.Tracker()
    /// Hur många meter kameran är från marken i läget Nära nissen (ungefär 12 meter i bredd)
    private let closeUpDistance = 35.0
    @Environment(\.scenePhase) private var scenePhase
    @State private var plot: Plot? = Settings.plot
    @State private var editing = Settings.plot == nil
    @State private var showTrail = Settings.showTrail
    @State private var showAbout = false
    @State private var showGuide = demo == "guide"
    @State private var showSettings = false
    // Första gången: välkomstrutan och sedan introduktionen
    @State private var showWelcome = !Settings.welcomed
    @State private var message: String?
    @State private var camera: MapCameraPosition = .region(MKCoordinateRegion(
        center: CLLocationCoordinate2D(latitude: 62, longitude: 15),
        span: MKCoordinateSpan(latitudeDelta: 18, longitudeDelta: 18)
    ))
    private let seed = Settings.seed

    var body: some View {
        // Under jakten behövs fler bilder i sekunden, så att nissens spurt syns
        TimelineView(.periodic(from: .now, by: chase == nil ? 1 : 0.1)) { context in
            let nisse = nissePosition(context.date)
            ZStack {
                map(now: context.date, nisse: nisse)
                VStack(spacing: 8) {
                    // (i) och kugghjulet uppe till höger, alltid synliga
                    HStack(alignment: .top, spacing: 8) {
                        status(now: context.date)
                        VStack(spacing: 6) {
                            Button { showGuide = true } label: { Image(systemName: "info.circle").frame(width: 24, height: 24) }
                            Button { showSettings = true } label: { Image(systemName: "gearshape").frame(width: 24, height: 24) }
                            // Föräldraläget: håll inne i tre sekunder; ett vanligt tryck visar en påminnelse
                            Image(systemName: "figure.and.child.holdinghands")
                                .frame(width: 24, height: 24)
                                .padding(.horizontal, 12).padding(.vertical, 7)
                                .background(Color(.systemBackground).opacity(0.93), in: RoundedRectangle(cornerRadius: 8))
                                .contentShape(Rectangle())
                                .onTapGesture { message = String(localized: "parent_hold") }
                                .onLongPressGesture(minimumDuration: 3) { editing = false; chase = nil; parentMode = true }
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(Color(.systemBackground).opacity(0.93))
                        .foregroundStyle(Color(red: 0.70, green: 0.13, blue: 0.17))
                        .overlay(alignment: .top) {
                            // Termometern när barnen letar efter dockan
                            if let m = huntMeters() {
                                ThermometerView(warmth: DollHunt.warmth(m)).offset(y: 160)
                            }
                        }
                    }
                    Spacer()
                    // Gatubilden: knappen när nissen syns från vägen, annars en rad om att han är på baksidan
                    if !editing, !parentMode, chase == nil, let p = plot, let cam = streetCamera {
                        if StreetView.visible(cam, p, StreetView.position(seed, context.date, cam, p), context.date) {
                            streetButton
                        } else {
                            let min = StreetView.minutesToVisit(context.date)
                            VStack(alignment: .leading, spacing: 2) {
                                Text("sv_behind").font(.subheadline).foregroundStyle(.secondary)
                                // Nedräkning till nästa besök vid vägen
                                Text(min > 0 ? String(format: String(localized: "sv_next_in"), min) : String(localized: "sv_coming"))
                                    .font(.subheadline.weight(.semibold))
                            }
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .padding(.horizontal, 16).padding(.vertical, 10)
                                .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 14))
                        }
                    }
                    if let m = message { messageCard(m) }
                    if parentMode { parentCard } else if editing { editCard } else { buttons }
                }
                .padding(12)
            }
            // Nära nissen: kameran följer honom
            .onChange(of: nisse) { _, n in
                guard closeUp, let n, let p = plot else { return }
                withAnimation(.easeInOut(duration: 0.9)) {
                    camera = .camera(MapCamera(centerCoordinate: p.coordinate(n), distance: closeUpDistance))
                }
            }
        }
        .onChange(of: closeUp) { _, on in
            guard let p = plot else { return }
            if on {
                let n = nissePosition(Date()) ?? NisseWalk.Spot(x: 0, y: 0)
                withAnimation(.easeInOut(duration: 0.9)) {
                    camera = .camera(MapCamera(centerCoordinate: p.coordinate(n), distance: closeUpDistance))
                }
            } else {
                focus(p, animated: true)
            }
        }
        .onAppear {
            if let p = plot { focus(p, animated: false) } else if !showWelcome { locator.request() }
            // Skärmbild av Nära nissen: börja nära honom
            if closeUp, let p = plot {
                camera = .camera(MapCamera(centerCoordinate: p.coordinate(nissePosition(Date()) ?? NisseWalk.Spot(x: 0, y: 0)), distance: closeUpDistance))
            }
            locator.startLive()
        }
        // Telefonens position följs bara medan appen syns
        .onChange(of: scenePhase) { _, phase in if phase == .active { locator.startLive() } else { locator.stopLive() } }
        .onChange(of: locator.location) { _, loc in
            guard let loc else { return }
            save(Plot(lat: loc.coordinate.latitude, lon: loc.coordinate.longitude, radius: plot?.radius ?? Plot.defaultRadius))
        }
        .onChange(of: locator.failed) { _, failed in
            if failed { message = String(localized: "no_location"); editing = true }
        }
        .sheet(isPresented: $showAbout) { about }
        .sheet(isPresented: $showGuide, onDismiss: { if plot == nil { locator.request() } }) {
            GuideView(onAbout: { showGuide = false; DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) { showAbout = true } }) { showGuide = false }
        }
        .sheet(isPresented: $showSettings) {
            LanguageView(store: store)
        }
        .alert(Text("welcome_title"), isPresented: $showWelcome) {
            Button("welcome_ok") { Settings.welcomed = true; showGuide = true }
        } message: {
            Text(String(format: String(localized: "welcome_text"), store.price))
        }
        .fullScreenCover(isPresented: $streetOpen) {
            if let p = plot { StreetViewScreen(plot: p, seed: seed) { streetOpen = false } }
        }
        // Var Googles närmaste gatubild togs (gratis att fråga); behövs för att veta om nissen syns från vägen
        .task(id: plot) { streetCamera = nil; if let p = plot { streetCamera = await StreetView.nearestCamera(p) } }
        .onAppear { if store.phase == .reminder { message = String(format: String(localized: "trial_reminder"), store.price) } }
        .onChange(of: store.message) { _, m in if let m { message = m; store.message = nil } }
    }

    // MARK: Kartan

    /// Var nissen är: på sin vanliga runda, eller under jakten där telefonen jagar honom.
    private func nissePosition(_ now: Date) -> NisseWalk.Spot? {
        guard let p = plot else { return nil }
        guard let chase else { return StreetView.position(seed, now, streetCamera, p) }
        let live = locator.live
        let acc = live.flatMap { $0.horizontalAccuracy >= 0 ? $0.horizontalAccuracy : nil }
        return chase.update(phone: live.map { p.spot($0.coordinate) }, radius: p.radius,
                            catchMeters: Chase.catchMeters(acc), now: now)
    }

    private func map(now: Date, nisse: NisseWalk.Spot?) -> some View {
        MapReader { proxy in
            // Kameran får gå riktigt nära marken (Nära nissen)
            Map(position: $camera, bounds: MapCameraBounds(minimumDistance: 10)) {
                // Telefonens blå prick
                UserAnnotation()
                // Dockans gömställe, bara i föräldraläget: en guldprick
                if parentMode, let doll {
                    Annotation("", coordinate: doll) {
                        Circle().fill(Color(red: 1, green: 0.70, blue: 0)).frame(width: 18, height: 18)
                            .overlay(Circle().stroke(Color(red: 0.36, green: 0.25, blue: 0.22), lineWidth: 3))
                    }
                }
                if let p = plot {
                    MapCircle(center: p.center, radius: p.radius)
                        .foregroundStyle(Color.green.opacity(0.10))
                        .stroke(Color.green.opacity(0.8), style: StrokeStyle(lineWidth: 2.5, dash: [8, 6]))
                    if showTrail && chase == nil {
                        MapPolyline(coordinates: trail(p, now))
                            .stroke(Color.brown.opacity(0.75), style: StrokeStyle(lineWidth: 3, lineCap: .round, dash: [1, 7]))
                    }
                    if let nisse {
                        Annotation("", coordinate: p.coordinate(nisse), anchor: .bottom) {
                            // Benen tar steg när nissen flyttar sig; bara figuren ritas om så ofta
                            TimelineView(.periodic(from: .now, by: 0.22)) { t in
                                TomteView(step: NisseWalk.legStep(chase?.dashing(t.date) ?? (NisseWalk.isMoving(seed, t.date) || walkingToRoad(t.date)), t.date))
                            }
                            .frame(width: 44, height: 50).allowsHitTesting(false)
                        }
                    }
                }
            }
            // Flygbild: Apples satellitbild med vägnamn
            .mapStyle(aerial ? .hybrid(elevation: .flat, pointsOfInterest: .excludingAll)
                             : .standard(elevation: .flat, pointsOfInterest: .excludingAll))
            .mapControls { MapUserLocationButton(); MapCompass(); MapScaleView() }
            .onTapGesture { pt in
                guard let c = proxy.convert(pt, from: .local) else { return }
                if parentMode { setDoll(c); return }
                guard editing else { return }
                save(Plot(lat: c.latitude, lon: c.longitude, radius: plot?.radius ?? Plot.defaultRadius))
            }
        }
        .ignoresSafeArea()
    }

    /// Spåret räknas om bara en gång i minuten.
    @State private var trailCache: (minute: Int, plot: Plot, coords: [CLLocationCoordinate2D])?
    private func trail(_ p: Plot, _ now: Date) -> [CLLocationCoordinate2D] {
        let minute = Int(now.timeIntervalSince1970 / 60)
        if let c = trailCache, c.minute == minute, c.plot == p { return c.coords }
        let coords = NisseWalk.trail(seed, now).map(p.coordinate)
        DispatchQueue.main.async { trailCache = (minute, p, coords) }
        return coords
    }

    private func save(_ p: Plot) {
        plot = p
        Settings.plot = p
        focus(p, animated: true)
    }

    private func focus(_ p: Plot, animated: Bool) {
        let region = MKCoordinateRegion(center: p.center, latitudinalMeters: p.radius * 4, longitudinalMeters: p.radius * 4)
        if animated { withAnimation(.easeInOut(duration: 0.6)) { camera = .region(region) } } else { camera = .region(region) }
    }

    // MARK: Rutorna

    /// Varmt eller kallt: hur långt telefonen är från dockan, och om det blir varmare eller kallare.
    private func hunt() -> (key: String, trend: String?)? {
        guard let doll, !parentMode, !editing, chase == nil else { return nil }
        guard let live = locator.live else { return ("hunt_no_location", nil) }
        let m = DollHunt.distance((live.coordinate.latitude, live.coordinate.longitude), (doll.latitude, doll.longitude))
        let trend: String? = switch dollTracker.update(m) {
        case .warmer: "hunt_warmer"
        case .colder: "hunt_colder"
        case .none: nil
        }
        return (DollHunt.key(DollHunt.level(m)), trend)
    }

    /// Om nissen just nu går till eller från vägen (då tar benen steg).
    private func walkingToRoad(_ now: Date) -> Bool {
        guard streetCamera != nil else { return false }
        let w = StreetView.visitWeight(now)
        return w > 0 && w < 1
    }

    /// Avståndet till dockan när barnen letar (för termometern).
    private func huntMeters() -> Double? {
        guard let doll, !parentMode, !editing, chase == nil, let live = locator.live else { return nil }
        return DollHunt.distance((live.coordinate.latitude, live.coordinate.longitude), (doll.latitude, doll.longitude))
    }

    private func setDoll(_ c: CLLocationCoordinate2D) {
        doll = c; DollHunt.spot = (c.latitude, c.longitude); dollTracker = DollHunt.Tracker()
    }

    private var parentCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("parent_hint").font(.subheadline)
            if doll == nil { Text("doll_none").font(.footnote).foregroundStyle(.secondary) }
            // Föräldern står vid dockan: telefonens position blir gömstället
            Button { if let c = locator.live?.coordinate { setDoll(c) } } label: {
                Label("doll_here", systemImage: "location.fill").frame(maxWidth: .infinity)
            }
            .buttonStyle(.bordered).disabled(locator.live == nil)
            HStack {
                Button("doll_remove") { doll = nil; DollHunt.spot = nil; dollTracker = DollHunt.Tracker() }
                    .buttonStyle(.bordered).disabled(doll == nil)
                Spacer()
                Button("done") { parentMode = false }.buttonStyle(.borderedProminent)
            }
        }
        .padding(14)
        .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 14))
        .tint(Color(red: 0.70, green: 0.13, blue: 0.17))
    }

    private func status(now: Date) -> some View {
        let key: String
        let h = hunt()
        if parentMode { key = "parent_mode" }
        else if let h { key = h.key }
        else if plot == nil { key = "first_hint" }
        else if editing { key = "move_plot" }
        else if let chase { key = now.timeIntervalSince(chase.lastDash) < 4 ? "chase_fled" : "chase_waiting" }
        else if streetCamera != nil, StreetView.visitWeight(now) >= 1 { key = "status_peeking" }
        else {
            switch NisseWalk.state(seed, now) {
            case .walking: key = "status_walking"
            case .resting: key = "status_resting"
            case .outside: key = "status_outside"
            case .sleeping: key = "status_sleeping"
            }
        }
        return VStack(alignment: .leading, spacing: 2) {
            Text(LocalizedStringKey(key)).font(.headline)
            if let t = h?.trend { Text(LocalizedStringKey(t)).font(.subheadline) }
            if let chase, chase.dashes > 0 {
                Text(String(format: String(localized: "chase_count"), chase.dashes)).font(.subheadline)
            }
            Text(h != nil ? "hunt_title" : "pretend").font(.footnote).foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 16).padding(.vertical, 12)
        .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 14))
    }

    private var streetButton: some View {
        let left = StreetView.leftToday
        return Button {
            if left == 0 { message = String(localized: "sv_none_left") }
            else { StreetView.countOne(); streetOpen = true }
        } label: {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text("sv_button").font(.headline)
                    if left > 0 { Text(String(format: String(localized: "sv_left"), left)).font(.footnote) }
                }
                Spacer()
                // Tydlig knapp till höger
                Text(String(localized: "sv_look") + " ›").font(.headline)
                    .foregroundStyle(Color(red: 0.70, green: 0.13, blue: 0.17))
                    .padding(.horizontal, 14).padding(.vertical, 8)
                    .background(.white, in: Capsule())
            }
            .foregroundStyle(.white)
            .padding(.horizontal, 16).padding(.vertical, 12)
            .background(Color(red: 0.70, green: 0.13, blue: 0.17), in: RoundedRectangle(cornerRadius: 14))
            .shadow(radius: 4, y: 2)
            // Pulserar svagt så att man ser att det är en knapp
            .phaseAnimator([1.0, 1.035]) { v, s in v.scaleEffect(s) } animation: { _ in .easeInOut(duration: 0.7) }
        }
    }

    private func messageCard(_ m: String) -> some View {
        HStack {
            Text(m).font(.subheadline)
            Spacer()
            Button("close") { message = nil }
        }
        .padding(12)
        .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 14))
    }

    private var editCard: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("edit_hint").font(.subheadline)
            let r = plot?.radius ?? Plot.defaultRadius
            Text(String(format: String(localized: "size"), Int(r)))
            Slider(
                value: Binding(get: { r }, set: { v in if var p = plot { p.radius = v; plot = p; Settings.plot = p; focus(p, animated: false) } }),
                in: Plot.minRadius...Plot.maxRadius
            )
            .disabled(plot == nil)
            HStack {
                Button { locator.request() } label: { Label("my_location", systemImage: "location.fill") }
                    .buttonStyle(.bordered)
                Spacer()
                Button("done") { editing = false }
                    .buttonStyle(.borderedProminent)
                    .disabled(plot == nil)
            }
        }
        .padding(12)
        .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 14))
        .tint(Color(red: 0.70, green: 0.13, blue: 0.17))
    }

    private var buttons: some View {
        // Knapparna kan skrollas i sidled om de inte får plats
        HStack {
        ScrollView(.horizontal, showsIndicators: false) {
        HStack {
            Button("move_plot") { editing = true }.buttonStyle(.borderedProminent)
            Toggle(isOn: $closeUp) { Text("close_up") }
                .toggleStyle(.button).buttonStyle(.bordered)
            Toggle(isOn: $aerial) { Text("satellite") }
                .toggleStyle(.button).buttonStyle(.bordered)
            Toggle(isOn: Binding(get: { chase != nil }, set: { on in
                if !on { chase = nil; return }
                guard locator.allowed else { message = String(localized: "chase_no_location"); locator.startLive(); return }
                chase = Chase(StreetView.position(seed, Date(), streetCamera, plot))
            })) {
                Text(LocalizedStringKey(chase == nil ? "chase" : "chase_stop"))
            }
            .toggleStyle(.button).buttonStyle(.bordered)
            if chase == nil {
                Toggle(isOn: Binding(get: { showTrail }, set: { showTrail = $0; Settings.showTrail = $0 })) {
                    Text("trail")
                }
                .toggleStyle(.button).buttonStyle(.bordered)
            }
        }
        .padding(.horizontal, 8).padding(.vertical, 6)
        }
        // Egen bakgrund så att knapparna syns även på flygbilden
        .background(.regularMaterial, in: Capsule())
        }
        .tint(Color(red: 0.70, green: 0.13, blue: 0.17))
    }

    private var about: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    TomteView().frame(width: 70, height: 80).frame(maxWidth: .infinity)
                    Text("about_text")
                    Text("about_privacy_ios").font(.footnote).foregroundStyle(.secondary)
                }
                .padding()
            }
            .navigationTitle(Text("about_title"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("close") { showAbout = false } } }
        }
        .presentationDetents([.medium, .large])
    }
}

/// Nissen som kartmarkering: grå rock, vitt skägg och röd luva. Samma figur som i Android-appen.
struct TomteView: View {
    /// 0 = står stilla, 1 = vänster fot lyft, 2 = höger fot lyft (växlas när han går)
    var step = 0

    var body: some View {
        Canvas { ctx, size in
            let w = size.width, h = size.height
            func pt(_ x: Double, _ y: Double) -> CGPoint { CGPoint(x: w * x, y: h * y) }
            func circle(_ x: Double, _ y: Double, _ r: Double) -> Path {
                Path(ellipseIn: CGRect(x: w * (x - r), y: h * y - w * r, width: w * 2 * r, height: w * 2 * r))
            }
            ctx.fill(Path(ellipseIn: CGRect(x: w * 0.2, y: h * 0.88, width: w * 0.6, height: h * 0.11)), with: .color(.black.opacity(0.27)))
            // Korta ben och stövlar; den lyfta foten sitter lite högre
            for (i, x) in [0.37, 0.55].enumerated() {
                let lift = step == i + 1 ? 0.045 : 0
                ctx.fill(Path(CGRect(x: w * x, y: h * 0.78, width: w * 0.08, height: h * (0.11 - lift))),
                         with: .color(Color(red: 0.27, green: 0.27, blue: 0.31)))
                let bx = i == 0 ? 0.30 : 0.54
                ctx.fill(Path(ellipseIn: CGRect(x: w * bx, y: h * (0.86 - lift), width: w * 0.16, height: h * 0.07)),
                         with: .color(Color(red: 0.31, green: 0.20, blue: 0.16)))
            }
            ctx.fill(Path { p in p.move(to: pt(0.5, 0.45)); p.addLine(to: pt(0.747, 0.82)); p.addLine(to: pt(0.253, 0.82)); p.closeSubpath() },
                     with: .color(Color(red: 0.43, green: 0.43, blue: 0.46)))
            ctx.fill(circle(0.5, 0.47, 0.13), with: .color(Color(red: 0.95, green: 0.78, blue: 0.67)))
            ctx.fill(Path { p in p.move(to: pt(0.34, 0.5)); p.addQuadCurve(to: pt(0.66, 0.5), control: pt(0.5, 0.9)); p.closeSubpath() },
                     with: .color(.white))
            ctx.fill(circle(0.5, 0.5, 0.035), with: .color(Color(red: 0.87, green: 0.59, blue: 0.51)))
            ctx.fill(Path { p in
                p.move(to: pt(0.3, 0.44))
                p.addQuadCurve(to: pt(0.78, 0.12), control: pt(0.42, 0.05))
                p.addQuadCurve(to: pt(0.7, 0.44), control: pt(0.6, 0.22))
                p.closeSubpath()
            }, with: .color(Color(red: 0.78, green: 0.12, blue: 0.16)))
            ctx.fill(circle(0.8, 0.13, 0.06), with: .color(.white))
            ctx.stroke(circle(0.5, 0.47, 0.13), with: .color(.black.opacity(0.35)), lineWidth: 1)
        }
    }
}
