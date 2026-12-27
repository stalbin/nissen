import Foundation

/// Var nissen är just nu, helt på låtsas. Samma regler som i Android-appen (NisseWalk.kt), beskrivna i README.
///
/// Nissen går mellan punkter som byts var femte minut. Punkterna räknas fram ur ett frö (slumpat en gång per
/// installation) och tidpunkten, så att vägen han gått tidigare kan ritas upp i efterhand som ett spår.
/// Allt räknas i bråkdelar av tomtens radie: x österut, y norrut, 1.0 = tomtgränsen.
enum NisseWalk {
    static let segmentMin: Int64 = 5

    enum State { case walking, resting, outside, sleeping }

    struct Spot: Equatable {
        var x: Double
        var y: Double
        var dist: Double { hypot(x, y) }
    }

    private static func mix(_ v: UInt32) -> UInt32 {
        var h = v
        h ^= h >> 16
        h = h &* 0x7feb352d
        h ^= h >> 15
        h = h &* 0x846ca68b
        h ^= h >> 16
        return h
    }

    /// Ett tal i [0, 1) som bara beror på fröet, segmentet och vad det ska användas till.
    static func rnd(_ seed: Int32, _ k: Int64, _ salt: UInt32) -> Double {
        let h = mix(UInt32(bitPattern: seed) ^ mix(UInt32(truncatingIfNeeded: k) ^ mix(salt)))
        return Double(h) / 4294967296.0
    }

    private static func hourOf(_ k: Int64) -> Int {
        Calendar.current.component(.hour, from: Date(timeIntervalSince1970: TimeInterval(k * segmentMin * 60)))
    }

    /// Sannolikheten att nissen står kvar: han är ute mest i mörker och sover på dagen.
    static func restChance(_ hour: Int) -> Double {
        switch hour {
        case 10...13: return 0.9
        case 8...9, 14...15: return 0.55
        default: return 0.25
        }
    }

    static func isDay(_ hour: Int) -> Bool { (10...13).contains(hour) }

    /// Nissens tre favoritställen på tomten (ladugården, förrådet, trappan …), fasta för varje frö.
    private static func favorite(_ seed: Int32, _ i: Int64) -> Spot {
        let a = 2 * Double.pi * rnd(seed, -1000 - i, 21)
        let d = 0.25 + 0.6 * rnd(seed, -1000 - i, 22)
        return Spot(x: d * cos(a), y: d * sin(a))
    }

    /// Dit nissen går i segment k, utan hänsyn till vilopauser.
    private static func target(_ seed: Int32, _ k: Int64) -> Spot {
        let r3 = rnd(seed, k, 3)
        if r3 < 0.07 {
            // Ibland smiter han ut en bit utanför tomten
            let a = 2 * Double.pi * rnd(seed, k, 1)
            let d = 1.08 + 0.5 * rnd(seed, k, 2)
            return Spot(x: d * cos(a), y: d * sin(a))
        }
        if r3 < 0.40 {
            return favorite(seed, Int64(min(2, max(0, Int(rnd(seed, k, 4) * 3)))))
        }
        let a = 2 * Double.pi * rnd(seed, k, 1)
        let d = 0.92 * sqrt(rnd(seed, k, 2))
        return Spot(x: d * cos(a), y: d * sin(a))
    }

    private static func resting(_ seed: Int32, _ k: Int64) -> Bool { rnd(seed, k, 5) < restChance(hourOf(k)) }

    /// Där nissen är i början av segment k (står han kvar är det samma ställe som förra segmentet).
    static func waypoint(_ seed: Int32, _ k: Int64) -> Spot {
        var j = k
        while j > k - 288 && resting(seed, j) { j -= 1 }
        return target(seed, j)
    }

    private static func smooth(_ f: Double) -> Double { f * f * (3 - 2 * f) }

    /// Positionen vid en viss tidpunkt.
    static func position(_ seed: Int32, _ date: Date) -> Spot {
        let minutes = date.timeIntervalSince1970 / 60
        let k = Int64(floor(minutes / Double(segmentMin)))
        let f = (minutes - Double(k * segmentMin)) / Double(segmentMin)
        let a = waypoint(seed, k)
        let b = waypoint(seed, k + 1)
        // Han går den sista delen av segmentet och står still resten av tiden
        let walkFrom = 0.35 + 0.3 * rnd(seed, k, 6)
        let s = f < walkFrom ? 0 : smooth((f - walkFrom) / (1 - walkFrom))
        let len = hypot(b.x - a.x, b.y - a.y)
        // Lite vinglande när han går, så att han inte går spikrakt
        let moving = len > 0.01
        let wob = moving ? 0.06 * len * sin(Double.pi * s) * sin(7 * s + rnd(seed, k, 7) * 6) : 0
        let nx = moving ? -(b.y - a.y) / len : 0
        let ny = moving ? (b.x - a.x) / len : 0
        return Spot(x: a.x + (b.x - a.x) * s + nx * wob, y: a.y + (b.y - a.y) * s + ny * wob)
    }

    static func state(_ seed: Int32, _ date: Date) -> State {
        let now = position(seed, date)
        let before = position(seed, date.addingTimeInterval(-4))
        let moving = hypot(now.x - before.x, now.y - before.y) > 0.0005
        if now.dist > 1.0 { return .outside }
        if moving { return .walking }
        return isDay(Calendar.current.component(.hour, from: date)) ? .sleeping : .resting
    }

    /// Spåret de senaste timmarna, en punkt i minuten (äldst först).
    static func trail(_ seed: Int32, _ date: Date, hours: Int = 3) -> [Spot] {
        let end = floor(date.timeIntervalSince1970 / 60) * 60
        return stride(from: hours * 60, through: 0, by: -1).map {
            position(seed, Date(timeIntervalSince1970: end - Double($0) * 60))
        } + [position(seed, date)]
    }

    /// Om nissen flyttar sig just nu (då tar benen steg).
    static func isMoving(_ seed: Int32, _ now: Date) -> Bool {
        let a = position(seed, now), b = position(seed, now.addingTimeInterval(-1))
        return hypot(a.x - b.x, a.y - b.y) > 0.003
    }

    /// Vilken bild av benen som visas: 0 står stilla, annars 1 och 2 om vartannat.
    static func legStep(_ moving: Bool, _ now: Date) -> Int {
        moving ? 1 + Int(now.timeIntervalSince1970 / 0.22) % 2 : 0
    }
}

/// Jakten på nissen. Samma regler som i Android-appen (Chase.kt).
///
/// Nissen står kvar där han är tills telefonen kommer riktigt nära. Då smiter han på 1,5 sekunder till ett nytt
/// ställe 10–25 meter bort, ungefär bort från telefonen men inte för långt från tomten.
final class Chase {
    static let dash: TimeInterval = 1.5
    static let minCatch = 6.0
    static let maxCatch = 15.0
    static let maxDist = 1.25

    private var from: NisseWalk.Spot
    private var to: NisseWalk.Spot
    private var dashStart = Date.distantPast
    private(set) var lastDash = Date.distantPast
    private(set) var dashes = 0

    init(_ start: NisseWalk.Spot) { from = start; to = start }

    /// Hur nära telefonen måste komma: minst 6 m, mer om positionen är osäker, högst 15 m.
    static func catchMeters(_ accuracy: Double?) -> Double { min(maxCatch, max(minCatch, accuracy ?? minCatch)) }

    func position(_ now: Date) -> NisseWalk.Spot {
        let f = min(1, max(0, now.timeIntervalSince(dashStart) / Self.dash))
        let s = f * f * (3 - 2 * f)
        return NisseWalk.Spot(x: from.x + (to.x - from.x) * s, y: from.y + (to.y - from.y) * s)
    }

    func dashing(_ now: Date) -> Bool { now.timeIntervalSince(dashStart) < Self.dash }

    /// Flyttar nissen om telefonen är för nära. Ger var nissen är nu.
    func update(phone: NisseWalk.Spot?, radius: Double, catchMeters: Double, now: Date) -> NisseWalk.Spot {
        let cur = position(now)
        guard let phone, !dashing(now), hypot(cur.x - phone.x, cur.y - phone.y) * radius < catchMeters else { return cur }
        from = cur
        to = escape(cur, phone, radius)
        dashStart = now
        lastDash = now
        dashes += 1
        return cur
    }

    private func escape(_ cur: NisseWalk.Spot, _ phone: NisseWalk.Spot, _ radius: Double) -> NisseWalk.Spot {
        let away = atan2(cur.y - phone.y, cur.x - phone.x)
        let len = (10 + 15 * Double.random(in: 0..<1)) / radius
        let before = hypot(cur.x - phone.x, cur.y - phone.y)
        for i in 0..<12 {
            let spread = 1.1 + Double(i) * 0.25
            let a = away + (Double.random(in: 0..<1) - 0.5) * 2 * spread
            let c = NisseWalk.Spot(x: cur.x + len * cos(a), y: cur.y + len * sin(a))
            if c.dist <= Self.maxDist && hypot(c.x - phone.x, c.y - phone.y) > before { return c }
        }
        let a = atan2(-cur.y, -cur.x) + (Double.random(in: 0..<1) - 0.5)
        let c = NisseWalk.Spot(x: cur.x + len * cos(a), y: cur.y + len * sin(a))
        return c.dist <= Self.maxDist ? c : NisseWalk.Spot(x: c.x / c.dist * Self.maxDist, y: c.y / c.dist * Self.maxDist)
    }
}
