import SwiftUI

/// Introduktionen bakom (i). "Om nissen" visar traditionen och integriteten.
struct GuideView: View {
    let onAbout: () -> Void
    let onClose: () -> Void

    private let parts: [(LocalizedStringKey, LocalizedStringKey)] = [
        ("g_plot_h", "g_plot_t"), ("g_nisse_h", "g_nisse_t"), ("g_trail_h", "g_trail_t"),
        ("g_close_h", "g_close_t"), ("g_sat_h", "g_sat_t"), ("g_chase_h", "g_chase_t"), ("g_sv_h", "g_sv_t"), ("g_doll_h", "g_doll_t"), ("g_lang_h", "g_lang_t"),
    ]

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    ForEach(parts.indices, id: \.self) { i in
                        VStack(alignment: .leading, spacing: 3) {
                            Text(parts[i].0).font(.headline)
                            Text(parts[i].1)
                        }
                    }
                    Button("about_button", action: onAbout).buttonStyle(.bordered)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding()
            }
            .navigationTitle(Text("guide_title"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("guide_ok", action: onClose) } }
        }
        .tint(Color(red: 0.70, green: 0.13, blue: 0.17))
    }
}

/// Kugghjulet: välj språk. Texterna byts direkt.
struct LanguageView: View {
    @Environment(\.dismiss) private var dismiss
    @AppStorage("lang") private var lang = ""
    var onParent: () -> Void = {}

    var body: some View {
        NavigationStack {
            List {
                // Föräldraläget öppnas först när knappen hållits inne i tre sekunder
                Section(footer: Text("parent_hold")) {
                    Label("parent_mode", systemImage: "figure.and.child.holdinghands")
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .contentShape(Rectangle())
                        .onLongPressGesture(minimumDuration: 3) { onParent() }
                }
                Section(header: Text("language")) {
                    row("", Text("system_language"))
                    ForEach(AppLanguage.all, id: \.code) { l in row(l.code, Text(verbatim: l.name)) }
                }
            }
            .navigationTitle(Text("settings_title"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("close") { dismiss() } } }
        }
    }

    private func row(_ code: String, _ label: Text) -> some View {
        Button {
            AppLanguage.code = code
            lang = code
            dismiss()
        } label: {
            HStack {
                label.foregroundStyle(.primary)
                Spacer()
                if lang == code { Image(systemName: "checkmark").foregroundStyle(.tint) }
            }
        }
    }
}
