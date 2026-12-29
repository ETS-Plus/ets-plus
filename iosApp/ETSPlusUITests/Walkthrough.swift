import XCTest

final class Walkthrough: XCTestCase {
    private var app: XCUIApplication!

    private func at(_ x: Double, _ y: Double) -> XCUICoordinate {
        app.coordinate(withNormalizedOffset: CGVector(dx: x, dy: y))
    }

    private func tap(_ x: Double, _ y: Double, wait: Double = 2.5) {
        at(x, y).tap()
        Thread.sleep(forTimeInterval: wait)
    }

    private func scroll(up: Bool) {
        let (from, to) = up ? (0.75, 0.35) : (0.35, 0.75)
        at(0.5, from).press(forDuration: 0.05, thenDragTo: at(0.5, to))
        Thread.sleep(forTimeInterval: 1.5)
    }

    private func back() {
        tap(0.07, 0.093, wait: 2.5)
    }

    private func allowNotifications() {
        let springboard = XCUIApplication(bundleIdentifier: "com.apple.springboard")
        for label in ["Allow", "Allow While Using App", "Autoriser", "Autoriser lorsque l’app est active"] {
            let button = springboard.buttons[label]
            if button.waitForExistence(timeout: 3) { button.tap(); break }
        }
        Thread.sleep(forTimeInterval: 1.5)
    }

    func testWalkthrough() {
        continueAfterFailure = true
        app = XCUIApplication()
        app.launchArguments = ["-AppleLanguages", "(en)", "-AppleLocale", "en_CA"]
        app.launch()
        Thread.sleep(forTimeInterval: 5)

        at(0.5, 0.25).press(forDuration: 1.5)
        allowNotifications()
        Thread.sleep(forTimeInterval: 3)

        scroll(up: true)
        scroll(up: false)

        tap(0.91, 0.525, wait: 4)
        back()
        tap(0.91, 0.706, wait: 4)
        scroll(up: true)
        scroll(up: false)
        back()

        tap(0.375, 0.92, wait: 3)
        tap(0.5, 0.24, wait: 4)
        scroll(up: true)
        back()

        tap(0.625, 0.92, wait: 2)
        allowNotifications()
        Thread.sleep(forTimeInterval: 3)
        tap(0.17, 0.162, wait: 2.5)
        tap(0.5, 0.17, wait: 6)
        tap(0.5, 0.33, wait: 5)
        scroll(up: true)
        scroll(up: false)
        tap(0.085, 0.10, wait: 2.5)
        tap(0.07, 0.093, wait: 2.5)

        tap(0.875, 0.92, wait: 2.5)
        tap(0.5, 0.29, wait: 3)
        back()
        tap(0.5, 0.57, wait: 3)
        back()

        tap(0.125, 0.92, wait: 3)
    }
}
