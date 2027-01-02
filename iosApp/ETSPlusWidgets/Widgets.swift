import SwiftUI
import WidgetKit

private let appGroup = "group.ca.synocti.etsplus"

struct Snapshot: Decodable {
    struct ClassRow: Decodable, Hashable { let course, kind, room, starts, ends, endsAt, color: String }
    struct Schedule: Decodable { let title, empty: String; let classes: [ClassRow] }
    struct Progress: Decodable { let empty: String; let session: String?; let fraction: Double?; let week: String? }
    struct MarkRow: Decodable, Hashable { let title, course, mark, color: String }
    struct Marks: Decodable { let title, empty: String; let rows: [MarkRow] }
    let schedule: Schedule
    let progress: Progress
    let marks: Marks

    static func load() -> Snapshot? {
        guard let dir = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: appGroup),
              let data = try? Data(contentsOf: dir.appendingPathComponent("Library/Files/widgets.json"))
        else { return nil }
        return try? JSONDecoder().decode(Snapshot.self, from: data)
    }
}

struct Entry: TimelineEntry {
    let date: Date
    let snapshot: Snapshot?
}

struct Provider: TimelineProvider {
    func placeholder(in context: Context) -> Entry { Entry(date: .now, snapshot: nil) }

    func getSnapshot(in context: Context, completion: @escaping (Entry) -> Void) {
        completion(Entry(date: .now, snapshot: Snapshot.load()))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<Entry>) -> Void) {
        let snapshot = Snapshot.load()

        let formatter = DateFormatter()
        formatter.dateFormat = "yyyy-MM-dd'T'HH:mm:ss"
        let ends = (snapshot?.schedule.classes ?? []).compactMap { formatter.date(from: $0.endsAt) }.filter { $0 > .now }
        let next = ([Date.now.addingTimeInterval(30 * 60)] + ends).min()!
        completion(Timeline(entries: [Entry(date: .now, snapshot: snapshot)], policy: .after(next)))
    }
}

extension Color {
    init(hex: String) {
        let value = UInt64(hex.dropFirst(), radix: 16) ?? 0
        self.init(red: Double((value >> 16) & 0xFF) / 255, green: Double((value >> 8) & 0xFF) / 255, blue: Double(value & 0xFF) / 255)
    }
}

private struct Header: View {
    let title: String
    var body: some View {
        Text(title).font(.subheadline.weight(.semibold)).foregroundStyle(.secondary)
    }
}

struct ScheduleView: View {
    let entry: Entry
    @Environment(\.widgetFamily) private var family

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            if let schedule = entry.snapshot?.schedule {
                Header(title: schedule.title)
                if schedule.classes.isEmpty {
                    Spacer()
                    Text(schedule.empty).font(.footnote).foregroundStyle(.secondary)
                    Spacer()
                } else {
                    ForEach(schedule.classes.prefix(family == .systemLarge ? 6 : (family == .systemMedium ? 3 : 2)), id: \.self) { row in
                        HStack(spacing: 8) {
                            RoundedRectangle(cornerRadius: 2).fill(Color(hex: row.color)).frame(width: 4)
                            VStack(alignment: .leading, spacing: 1) {
                                Text(family == .systemSmall ? row.course : "\(row.course) · \(row.kind)")
                                    .font(.footnote.weight(.semibold)).lineLimit(1)
                                Text(family == .systemSmall ? row.starts : [ "\(row.starts) – \(row.ends)", row.room ].filter { !$0.isEmpty }.joined(separator: " · "))
                                    .font(.caption).foregroundStyle(.secondary).lineLimit(1)
                            }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    Spacer(minLength: 0)
                }
            } else {
                Header(title: "ÉTS+")
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
    }
}

struct ProgressView: View {
    let entry: Entry
    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            if let progress = entry.snapshot?.progress, let session = progress.session, let fraction = progress.fraction {
                HStack(alignment: .firstTextBaseline) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(session).font(.headline).lineLimit(1)
                        if let week = progress.week, !week.isEmpty {
                            Text(week).font(.caption).foregroundStyle(.secondary).lineLimit(1)
                        }
                    }
                    Spacer()
                    Text("\(Int(fraction * 100)) %").font(.title2.weight(.medium)).foregroundStyle(.tint)
                }
                SwiftUI.ProgressView(value: fraction).tint(.accentColor)
            } else {
                Text(entry.snapshot?.progress.empty ?? "ÉTS+").font(.footnote).foregroundStyle(.secondary)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

struct MarksView: View {
    let entry: Entry
    @Environment(\.widgetFamily) private var family

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            if let marks = entry.snapshot?.marks {
                Header(title: marks.title)
                if marks.rows.isEmpty {
                    Spacer()
                    Text(marks.empty).font(.footnote).foregroundStyle(.secondary)
                    Spacer()
                } else {
                    ForEach(marks.rows.prefix(family == .systemSmall ? 3 : 4), id: \.self) { row in
                        HStack(spacing: 8) {
                            Circle().fill(Color(hex: row.color)).frame(width: 8, height: 8)
                            if family != .systemSmall {
                                VStack(alignment: .leading, spacing: 0) {
                                    Text(row.title).font(.footnote).lineLimit(1)
                                    Text(row.course).font(.caption2).foregroundStyle(.secondary).lineLimit(1)
                                }
                            } else {
                                Text(row.course).font(.footnote).lineLimit(1)
                            }
                            Spacer()
                            Text(row.mark).font(.footnote.weight(.semibold))
                        }
                    }
                    Spacer(minLength: 0)
                }
            } else {
                Header(title: "ÉTS+")
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
    }
}

private extension View {
    @ViewBuilder func widgetBackground() -> some View {
        if #available(iOS 17.0, *) {
            containerBackground(.fill.tertiary, for: .widget)
        } else {
            padding().background(Color(.systemBackground))
        }
    }
}

struct ClassesWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "classes", provider: Provider()) { ScheduleView(entry: $0).widgetBackground() }
            .configurationDisplayName("widget_classes")
            .description("widget_classes_about")
            .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
    }
}

struct ProgressWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "progress", provider: Provider()) { ProgressView(entry: $0).widgetBackground() }
            .configurationDisplayName("widget_progress")
            .description("widget_progress_about")
            .supportedFamilies([.systemSmall, .systemMedium])
    }
}

struct MarksWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "marks", provider: Provider()) { MarksView(entry: $0).widgetBackground() }
            .configurationDisplayName("widget_marks")
            .description("widget_marks_about")
            .supportedFamilies([.systemSmall, .systemMedium])
    }
}

struct Departures: Decodable {
    struct Trip: Decodable, Hashable {
        let leave: Double
        let leaveText, arriveText, line, stop, boardText, duration: String
        let rail: Bool
        let color: String?
        var leaves: Date { Date(timeIntervalSince1970: leave) }
    }
    let title, empty: String
    let trips: [Trip]

    static func load() -> Departures? {
        guard let dir = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: appGroup),
              let data = try? Data(contentsOf: dir.appendingPathComponent("Library/Files/transport.json"))
        else { return nil }
        return try? JSONDecoder().decode(Departures.self, from: data)
    }
}

struct DeparturesEntry: TimelineEntry {
    let date: Date
    let departures: Departures?
    var upcoming: [Departures.Trip] { (departures?.trips ?? []).filter { $0.leaves > date } }
}

struct DeparturesProvider: TimelineProvider {
    func placeholder(in context: Context) -> DeparturesEntry { DeparturesEntry(date: .now, departures: nil) }

    func getSnapshot(in context: Context, completion: @escaping (DeparturesEntry) -> Void) {
        completion(DeparturesEntry(date: .now, departures: Departures.load()))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<DeparturesEntry>) -> Void) {
        let departures = Departures.load()
        let times = (departures?.trips ?? []).map(\.leaves).filter { $0 > .now }
        let entries = [DeparturesEntry(date: .now, departures: departures)] + times.map { DeparturesEntry(date: $0, departures: departures) }
        let next = ([Date.now.addingTimeInterval(30 * 60)] + times.suffix(1)).max()!
        completion(Timeline(entries: entries, policy: .after(next)))
    }
}

private struct LineBadge: View {
    let trip: Departures.Trip
    var body: some View {
        HStack(spacing: 3) {
            Image(systemName: trip.rail ? "tram.fill" : (trip.line.isEmpty ? "figure.walk" : "bus.fill")).font(.caption)
            if !trip.line.isEmpty {
                Text(trip.line)
                    .font(.caption.weight(.bold))
                    .padding(.horizontal, 5).padding(.vertical, 1)
                    .background(RoundedRectangle(cornerRadius: 4).fill(trip.color.map { Color(hex: $0) } ?? Color.secondary.opacity(0.2)))
                    .foregroundStyle(trip.color == nil ? Color.primary : Color.white)
            }
        }
    }
}

struct DeparturesView: View {
    let entry: DeparturesEntry
    @Environment(\.widgetFamily) private var family

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Header(title: entry.departures?.title ?? "ÉTS+")
            if let first = entry.upcoming.first {
                HStack(alignment: .firstTextBaseline) {
                    LineBadge(trip: first)
                    Spacer()
                    Text(first.leaves, style: .relative).font(.headline).monospacedDigit().lineLimit(1)
                }
                Text([first.stop.isEmpty ? nil : first.stop, first.boardText.isEmpty ? nil : first.boardText].compactMap { $0 }.joined(separator: " · "))
                    .font(.caption).foregroundStyle(.secondary).lineLimit(1)
                Text("\(first.leaveText) – \(first.arriveText) · \(first.duration)").font(.caption).foregroundStyle(.secondary).lineLimit(1)
                if family != .systemSmall {
                    ForEach(entry.upcoming.dropFirst().prefix(2), id: \.self) { trip in
                        HStack {
                            LineBadge(trip: trip)
                            Text("\(trip.leaveText) – \(trip.arriveText)").font(.caption).lineLimit(1)
                            Spacer()
                            Text(trip.duration).font(.caption).foregroundStyle(.secondary)
                        }
                    }
                }
                Spacer(minLength: 0)
            } else {
                Spacer()
                Text(entry.departures?.empty ?? "").font(.footnote).foregroundStyle(.secondary)
                Spacer()
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
    }
}

struct DeparturesWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "departures", provider: DeparturesProvider()) { DeparturesView(entry: $0).widgetBackground() }
            .configurationDisplayName("widget_departures")
            .description("widget_departures_about")
            .supportedFamilies([.systemSmall, .systemMedium])
    }
}

@main
struct ETSPlusWidgets: WidgetBundle {
    var body: some Widget {
        ClassesWidget()
        ProgressWidget()
        MarksWidget()
        DeparturesWidget()
    }
}
