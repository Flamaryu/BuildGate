// Lets people pinch to zoom the app, which draws on one canvas and otherwise keeps every touch.
// These listeners run before the app's own and hide a touch from it once the browser should have it.
(function () {
    var view = window.visualViewport;
    if (!view || !window.PointerEvent) return;

    var first = null;        // the finger that started this gesture
    var keptInApp = false;   // the photo editor uses pinch itself
    var browserOwns = false; // the app sees nothing more until every finger has lifted

    function letBrowserHaveIt() {
        if (browserOwns) return;
        browserOwns = true;
        if (first && first.target) {
            // The app saw this finger go down. Without a cancel it would treat the lift as a tap.
            var cancel = new PointerEvent('pointercancel', {
                pointerId: first.id, pointerType: 'touch', isPrimary: true, bubbles: true, composed: true
            });
            cancel.fromTouchScript = true;
            first.target.dispatchEvent(cancel);
        }
    }

    // While zoomed in, one finger moves the zoomed view until it reaches an edge, then scrolls the app.
    function shouldPanZoomedView(event) {
        if (view.scale <= 1.01) return false;
        var dx = event.clientX - first.x, dy = event.clientY - first.y;
        if (Math.abs(dx) > Math.abs(dy)) return true;
        var lowest = document.documentElement.clientHeight - view.height;
        return dy > 0 ? view.offsetTop > 1 : view.offsetTop < lowest - 1;
    }

    ['pointerdown', 'pointermove', 'pointerup', 'pointercancel'].forEach(function (type) {
        window.addEventListener(type, function (event) {
            if (event.pointerType !== 'touch' || event.fromTouchScript || keptInApp) return;
            if (type === 'pointerdown') {
                if (event.isPrimary) {
                    browserOwns = false;
                    first = {
                        id: event.pointerId, target: event.composedPath()[0],
                        x: event.clientX, y: event.clientY, decided: false
                    };
                } else {
                    letBrowserHaveIt();
                }
            } else if (type === 'pointermove' && first && !first.decided && !browserOwns) {
                first.decided = true;
                if (shouldPanZoomedView(event)) letBrowserHaveIt();
            }
            if (browserOwns) event.stopImmediatePropagation();
        }, { capture: true });
    });

    ['touchstart', 'touchmove', 'touchend'].forEach(function (type) {
        window.addEventListener(type, function (event) {
            if (browserOwns) event.stopImmediatePropagation();
        }, { capture: true, passive: true });
    });

    // The app sets its canvas to scrolling only, inside a shadow root that styles.css cannot reach.
    function appCanvas() {
        var host = Array.prototype.find.call(document.querySelectorAll('body div'), function (d) { return d.shadowRoot; });
        return host && host.shadowRoot.querySelector('canvas');
    }
    function allowPinch() {
        var canvas = appCanvas();
        if (!canvas) return requestAnimationFrame(allowPinch);
        canvas.style.touchAction = 'pan-x pan-y pinch-zoom';
    }
    allowPinch();

    window.buildGateKeepPinch = function (active) {
        keptInApp = active;
        browserOwns = false;
        var canvas = appCanvas();
        if (canvas) canvas.style.touchAction = active ? 'none' : 'pan-x pan-y pinch-zoom';
    };

    // styles.css turns off the browser's pull to refresh. The same rule also stops up and down
    // dragging of a zoomed view, so lift it while zoomed.
    view.addEventListener('resize', function () {
        var value = view.scale > 1.01 ? 'auto' : '';
        document.documentElement.style.overscrollBehaviorY = value;
        document.body.style.overscrollBehaviorY = value;
    });
})();
