const motion = matchMedia("(prefers-reduced-motion: no-preference)");

export function pulseSuccess(element) {
    if (!motion.matches) return;
    element.animate([
        { boxShadow: "0 0 0 0 var(--accent-tint)" },
        { boxShadow: "0 0 0 .3rem var(--accent-tint)", offset: .4 },
        { boxShadow: "0 0 0 .45rem transparent" }
    ], { duration: 400, easing: "ease-out" });
}

export function addEdgeResistance(scroller, content) {
    let resistance;
    let touchY;

    function pull(delta) {
        if (!motion.matches || !delta || resistance?.playState === "running") return;
        const limit = scroller.scrollHeight - scroller.clientHeight;
        if (limit <= 1) return;
        if (delta < 0 ? scroller.scrollTop > 1 : scroller.scrollTop < limit - 1) return;
        const distance = Math.sign(delta) * Math.min(10, Math.max(3, Math.abs(delta) * .15));
        resistance = content.animate([
            { transform: "translateY(0)" },
            { transform: `translateY(${-distance}px)`, offset: .28 },
            { transform: "translateY(0)" }
        ], { duration: 240, easing: "ease-out" });
    }

    scroller.addEventListener("wheel", event => {
        if (!event.ctrlKey && Math.abs(event.deltaY) > Math.abs(event.deltaX)) pull(event.deltaY);
    }, { passive: true });
    scroller.addEventListener("touchstart", event => {
        touchY = event.touches.length === 1 ? event.touches[0].clientY : undefined;
    }, { passive: true });
    scroller.addEventListener("touchmove", event => {
        if (touchY === undefined || event.touches.length !== 1) return;
        const nextY = event.touches[0].clientY;
        pull(touchY - nextY);
        touchY = nextY;
    }, { passive: true });
    scroller.addEventListener("touchend", () => { touchY = undefined; }, { passive: true });
    scroller.addEventListener("touchcancel", () => { touchY = undefined; }, { passive: true });
    motion.addEventListener("change", () => {
        if (!motion.matches) resistance?.cancel();
    });
}
