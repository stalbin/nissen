import Foundation

/// Leta efter nissedockan: en vuxen märker ut var dockan är gömd,
/// och appen säger varmt eller kallt efter hur långt telefonen är från den. Samma regler som i Android-appen.
enum DollHunt {
    enum Level { case ice, cold, cool, warm, hot, found }
    enum Trend { case none, warmer, colder }

    /// Avstånd i meter till dockan. GPS:en missar ofta några meter, så "hittad" är inom 3 meter.
    static func level(_ meters: Double) -> Level {
        switch meters {
        case ..<3: return .found
        case ..<6: return .hot
        case ..<12: return .warm
        case ..<20: return .cool
        case ..<35: return .cold
        default: return .ice
        }
    }

    static func key(_ l: Level) -> String {
        switch l {
        case .ice: return "hunt_ice"
        case .cold: return "hunt_cold"
        case .cool: return "hunt_cool"
        case .warm: return "hunt_warm"
        case .hot: return "hunt_hot"
        case .found: return "hunt_found"
        }
    }

    /// Varmare eller kallare jämfört med förra mätningen, när skillnaden är minst 1,5 meter.
    final class Tracker {
        private var ref: Double?
        private(set) var trend = Trend.none

        @discardableResult
        func update(_ meters: Double) -> Trend {
            if let r = ref {
                if r - meters >= 1.5 { trend = .warmer; ref = meters }
                else if meters - r >= 1.5 { trend = .colder; ref = meters }
            } else { ref = meters }
            return trend
        }
    }

    /// Hur högt termometern står: 0 = iskallt (35 m eller mer), 1 = dockan hittad (3 m).
    static func warmth(_ meters: Double) -> Double { min(1, max(0.04, (35 - meters) / 32)) }

    static func distance(_ a: (Double, Double), _ b: (Double, Double)) -> Double {
        let dx = (b.1 - a.1) * 111_320 * cos(a.0 * .pi / 180), dy = (b.0 - a.0) * 111_320
        return hypot(dx, dy)
    }

    /// Var dockan ligger, sparat i telefonen.
    static var spot: (Double, Double)? {
        get {
            let d = UserDefaults.standard
            guard d.object(forKey: "docka.lat") != nil else { return nil }
            return (d.double(forKey: "docka.lat"), d.double(forKey: "docka.lon"))
        }
        set {
            let d = UserDefaults.standard
            if let v = newValue { d.set(v.0, forKey: "docka.lat"); d.set(v.1, forKey: "docka.lon") }
            else { d.removeObject(forKey: "docka.lat"); d.removeObject(forKey: "docka.lon") }
        }
    }
}
