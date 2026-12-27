// Väljer ett frö (seed) där nissen går omkring på tomten den närmaste kvarten, för skärmbilderna till App Store.
// Kompileras ihop med ios/Nissen/NisseWalk.swift av arbetsflödet skarmbilder.yml (som main.swift).
import Foundation

let now = Date()
for s in Int32(1)...Int32(400_000) {
    var ok = true
    for k in stride(from: 0, through: 900, by: 20) {
        let d = now.addingTimeInterval(Double(k))
        if NisseWalk.state(s, d) != .walking || NisseWalk.position(s, d).dist > 0.8 { ok = false; break }
    }
    if ok { print(s); exit(0) }
}
print(12345)
