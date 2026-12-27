import SwiftUI

/// Introduktionen bakom (i). "Om nissen" visar traditionen och integriteten.
struct GuideView: View {
    let onAbout: () -> Void
    let onClose: () -> Void
    @State private var atEnd = false

    private let parts: [(LocalizedStringKey, LocalizedStringKey)] = [
        ("g_plot_h", "g_plot_t"), ("g_nisse_h", "g_nisse_t"), ("g_trail_h", "g_trail_t"),
        ("g_close_h", "g_close_t"), ("g_sat_h", "g_sat_t"), ("g_chase_h", "g_chase_t"), ("g_doll_h", "g_doll_t"), ("g_sv_h", "g_sv_t"), ("g_lang_h", "g_lang_t"),
    ]

    var body: some View {
        NavigationStack {
            ScrollViewReader { reader in
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    ForEach(parts.indices, id: \.self) { i in
                        VStack(alignment: .leading, spacing: 3) {
                            Text(parts[i].0).font(.headline)
                            Text(parts[i].1)
                        }
                        .id(i)
                    }
                    Button("about_button", action: onAbout).buttonStyle(.bordered)
                        .id("slut")
                        .onAppear { atEnd = true }
                        .onDisappear { atEnd = false }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding()
                .padding(.bottom, 40)
            }
            // Pil nedåt så länge det finns mer att läsa; ett tryck rullar till slutet
            .overlay(alignment: .bottom) {
                if !atEnd {
                    Button { withAnimation { reader.scrollTo("slut", anchor: .bottom) } } label: {
                        Image(systemName: "chevron.down").font(.title2.bold()).padding(12)
                    }
                    .buttonStyle(.borderedProminent).clipShape(Circle())
                    .padding(.bottom, 8)
                }
            }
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

    var body: some View {
        NavigationStack {
            List {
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
