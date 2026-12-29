import Foundation
import StoreKit
import SwiftUI

/// Provperiod och årsprenumeration, som i Android-appen.
///
/// Tre dygn gratis, räknat från första gången appen öppnas (dag 2 visas en påminnelse). Sedan visas bara låssidan
/// tills man prenumererar. Prenumerationen (1 € per år) skapas i App Store Connect som en automatiskt förnyad
/// prenumeration med produkt-id `nissen_yearly`; priset sätts där.
@MainActor
final class Store: ObservableObject {
    static let productID = "nissen_yearly"
    static let trialDays = 3
    static let remindFromDay = 2

    enum Phase { case unlocked, quiet, reminder, locked }

    @Published private(set) var subscribed = UserDefaults.standard.bool(forKey: "licens.prenumererar")
    @Published private(set) var product: Product?
    @Published var message: String?

    private var updates: Task<Void, Never>?

    init() {
        updates = Task { [weak self] in
            for await result in Transaction.updates {
                if case .verified(let t) = result { await t.finish() }
                await self?.refresh()
            }
        }
        Task { await refresh() }
    }

    deinit { updates?.cancel() }

    var price: String { product?.displayPrice ?? "1 €" }

    /// Första öppningen. Klockan räknas aldrig bakåt.
    private var firstOpen: Date {
        let d = UserDefaults.standard
        let now = Date().timeIntervalSince1970
        let last = max(now, d.double(forKey: "licens.senast"))
        d.set(last, forKey: "licens.senast")
        if d.object(forKey: "licens.forsta") == nil { d.set(last, forKey: "licens.forsta") }
        return Date(timeIntervalSince1970: d.double(forKey: "licens.forsta"))
    }

    var phase: Phase {
        if subscribed { return .unlocked }
        let last = max(Date().timeIntervalSince1970, UserDefaults.standard.double(forKey: "licens.senast"))
        let days = Int(max(0, last - firstOpen.timeIntervalSince1970) / 86_400)
        if days < Self.remindFromDay { return .quiet }
        if days < Self.trialDays { return .reminder }
        return .locked
    }

    func refresh() async {
        if product == nil { product = try? await Product.products(for: [Self.productID]).first }
        var active = false
        for await result in Transaction.currentEntitlements {
            if case .verified(let t) = result, t.productID == Self.productID, t.revocationDate == nil { active = true }
        }
        set(active)
    }

    func buy() async {
        guard let product else { message = String(localized: "store_unavailable"); return }
        do {
            switch try await product.purchase() {
            case .success(.verified(let t)):
                await t.finish()
                set(true)
                message = String(localized: "thanks")
            case .success(.unverified), .pending, .userCancelled: break
            @unknown default: break
            }
        } catch {
            message = String(localized: "store_unavailable")
        }
    }

    func restore() async {
        try? await AppStore.sync()
        await refresh()
    }

    private func set(_ v: Bool) {
        subscribed = v
        UserDefaults.standard.set(v, forKey: "licens.prenumererar")
    }
}

let privacyURL = URL(string: "https://stalbin.github.io/nissen/integritet.html")!
let eulaURL = URL(string: "https://www.apple.com/legal/internet-services/itunes/dev/stdeula/")!

/// Prenumerationssidan: låssidan när provperioden är slut, och samma sida från kugghjulet under provperioden
/// (så att pris, villkor och köpknapp alltid går att nå).
struct LockedView: View {
    @ObservedObject var store: Store
    var locked = true

    var body: some View {
        VStack(spacing: 16) {
            Spacer()
            TomteView().frame(width: 100, height: 115)
            Text(LocalizedStringKey(locked ? "locked_title" : "sub_title")).font(.title2.weight(.semibold))
            if store.subscribed {
                Text("sub_active").multilineTextAlignment(.center)
            } else {
                if !locked { Text("sub_trial").multilineTextAlignment(.center) }
                Text(String(format: String(localized: "locked_text"), store.price)).multilineTextAlignment(.center)
                Button {
                    Task { await store.buy() }
                } label: {
                    Text(String(localized: "subscribe") + " · " + store.price).frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .controlSize(.large)
                .disabled(store.product == nil)
                if let m = store.message { Text(m).font(.footnote).foregroundStyle(.red) }
            }
            Text("terms").font(.footnote).foregroundStyle(.secondary).multilineTextAlignment(.center)
            HStack(spacing: 20) {
                Button("restore") { Task { await store.restore() } }
                Link(String(localized: "privacy_link"), destination: privacyURL)
                Link(String(localized: "eula_link"), destination: eulaURL)
            }
            .font(.footnote)
            Spacer()
        }
        .padding(28)
        .tint(Color(red: 0.70, green: 0.13, blue: 0.17))
    }
}
