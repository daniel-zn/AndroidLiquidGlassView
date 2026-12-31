#!/usr/bin/env python3
"""Machine-checked invariants of the glass. Run: pip install z3-solver && python3 invariants.py

Each invariant is put to Z3 for the current code, where it must hold for every input, and where
the code used to violate it also for version 1.1.0, where Z3 must find a counterexample.

What this does not cover: the formulas are transcribed from the code by hand. Shader maths is
proved over the reals, not over GPU floats. The state machines model the documented behaviour of
android.view.View. The property tests in core/src/test check the real code against the framework.
"""
import sys
from z3 import *

results = []


def report(name, version, ok, detail):
    results.append(ok)
    print(f"{'ok  ' if ok else 'FAIL'} {version:7} {name}: {detail}", flush=True)


def solve(*facts):
    s = Solver()
    s.set("timeout", 50_000)
    s.add(*facts)
    return s.check(), s


def proved(name, assumptions, claim):
    result, s = solve(*assumptions, Not(claim))
    report(name, "current", result == unsat, "proved" if result == unsat else s.model() if result == sat else "unknown")


def refuted(name, assumptions, claim, show, version="1.1.0"):
    result, s = solve(*assumptions, Not(claim))
    detail = "no counterexample"
    if result == sat:
        m = s.model()
        detail = "counterexample " + ", ".join(f"{k}={m.eval(v, model_completion=True)}" for k, v in show.items())
    report(name, version, result == sat, detail)


def lo(a, b): return If(a < b, a, b)
def hi(a, b): return If(a > b, a, b)
def mag(a): return If(a < 0, -a, a)


# ---- Shader geometry. (ax, ay) is the pixel in the positive quadrant, relative to the centre. ----
hw, hh, r, ax, ay, rim, amount = Reals("hw hh r ax ay rim amount")
glass = [hw >= Q(1, 2), hh >= Q(1, 2), r >= 0, rim > 0, 0 <= ax, ax <= hw, 0 <= ay, ay <= hh]
fits = [r <= hw, r <= hh]


def hypot(name, x, y):
    """A fresh variable constrained to be sqrt(x^2 + y^2)."""
    n = Real(name)
    return n, [n >= 0, n * n == x * x + y * y]


cx, cy = ax - (hw - r), ay - (hh - r)
corner, corner_def = hypot("corner", hi(cx, 0), hi(cy, 0))
sd = corner + lo(hi(cx, cy), 0) - r
# What the rounded clip of the view keeps. Path and Outline shrink an oversized radius to fit.
fit = lo(r, lo(hw, hh))
kx, ky = ax - (hw - fit), ay - (hh - fit)
in_clip = Or(kx <= 0, ky <= 0, kx * kx + ky * ky <= fit * fit)

proved("the shader's edge is the edge of the clip", glass + fits + corner_def, (sd <= 0) == in_clip)
refuted("the shader's edge is the edge of the clip", glass + corner_def + [r <= hh], (sd <= 0) == in_clip,
        dict(halfWidth=hw, halfHeight=hh, radius=r, x=ax, y=ay))

# Bend profile: x = 1 + min(sd, 0) / rim, d = offset * (1 - sqrt(1 - x^2)), only where -sd < rim.
x, root, depth = Reals("x root depth")
profile = [rim > 0, -depth < rim, x * rim == rim + lo(depth, 0)]
proved("the bend is defined everywhere in the rim", profile, And(0 <= x, x <= 1, 1 - x * x >= 0))
proved("a pixel never moves further than the offset", profile + [root >= 0, root * root == 1 - x * x],
       And(0 <= 1 - root, 1 - root <= 1))

# Direction of the bend: outside / len or the nearer axis, plus 0.3 towards the edge, normalised.
nx, ny, mx, my, s2 = Reals("nx ny mx my s2")
quadrant = [nx >= 0, ny >= 0, nx * nx + ny * ny == 1, mx >= 0, my >= 0, mx * mx + my * my == 1]
bx, by = nx + Q(3, 10) * mx, ny + Q(3, 10) * my
proved("the bend direction never degenerates", quadrant, bx * bx + by * by >= 1)
px, py = Reals("px py")
sign = lambda v: If(v > 0, 1, If(v < 0, -1, 0))
side = lambda v: If(v < 0, -1, 1)
gx, gy = mag(px) - (hw - amount), mag(py) - (hh - amount)  # amount stands for gradRadius here
axis = If(gx >= gy, 1, 0)
inner = [hw >= 1, hh >= 1, mag(px) <= hw, mag(py) <= hh, amount >= 30, amount <= hw, amount <= hh, gx < 0, gy < 0]
unit = lambda f: (f(px) * axis) ** 2 + (f(py) * (1 - axis)) ** 2 == 1
proved("no seam on the centre lines", inner, unit(side))
refuted("no seam on the centre lines", inner, unit(sign), dict(x=px, y=py, halfWidth=hw, halfHeight=hh))

tap, size, off = Reals("tap size off")
clamped = lo(hi(tap, Q(1, 2)), size - Q(1, 2))
proved("every sample is inside the glass", [size >= 1], And(clamped >= 0, clamped <= size))
refuted("every sample is inside the glass", [size == 144, off == -210, tap == Q(1, 2) - off, Q(1, 2) <= size],
        And(tap >= 0, tap <= size), dict(height=size, offset=off, sampledRow=tap))

taps = [(2, 0, 0, 1), (2, 1, 0, 1), (2, 2, 0, 1), (0, 2, 0, 1), (0, 2, Q(7, 3), 1), (0, 0, Q(7, 3), 1), (1, 0, Q(7, 3), 1)]
c = Reals("c0 c1 c2 c3")
proved("dispersion keeps flat colours", [], And(*[Sum([t[i] * c[i] for t in taps]) / 7 == c[i] for i in range(4)]))

rgb, alpha, tint, t = Reals("rgb alpha tint t")
colour = [0 <= rgb, rgb <= alpha, alpha <= 1, 0 <= tint, tint <= 1, 0 <= t, t <= 1]
mix = lambda a, b: a * (1 - t) + b * t
proved("tinting yields a valid premultiplied colour", colour, And(0 <= mix(rgb, tint), mix(rgb, tint) <= mix(alpha, 1), mix(alpha, 1) <= 1))
refuted("tinting yields a valid premultiplied colour", colour, mix(rgb, tint) <= alpha, dict(rgb=rgb, alpha=alpha, tint=tint, amount=t))

# ---- Setters, over every one of the 2^32 float bit patterns, NaN and infinities included. ----
F = Float32()
v, a, b = FP("v", F), FP("a", F), FP("b", F)
jmin = lambda p, q: If(Or(fpIsNaN(p), fpIsNaN(q)), fpNaN(F), fpMin(p, q))  # Java's Math.min
jmax = lambda p, q: If(Or(fpIsNaN(p), fpIsNaN(q)), fpNaN(F), fpMax(p, q))
bounds = [Not(fpIsNaN(a)), Not(fpIsNaN(b)), fpLEQ(a, b)]
proved("setters keep every float in range", bounds, And(fpLEQ(a, If(fpGT(v, a), jmin(v, b), a)), fpLEQ(If(fpGT(v, a), jmin(v, b), a), b)))
refuted("setters keep every float in range", bounds, And(fpLEQ(a, jmax(a, jmin(b, v))), fpLEQ(jmax(a, jmin(b, v)), b)), dict(input=v))

# The corner radius is a function of the last request and the size, whatever sizes came before.
want, w1, h1, w2, h2 = Reals("want w1 h1 w2 h2")
sizes = [want >= 0, w1 > 0, h1 > 0, w2 > 0, h2 > 0]
proved("the radius never exceeds half the shorter side", sizes, And(lo(want, lo(w1, h1) / 2) <= w1 / 2, lo(want, lo(w1, h1) / 2) <= h1 / 2))
refuted("the radius never exceeds half the shorter side", sizes, lo(want, h1 / 2) <= w1 / 2, dict(radius=want, width=w1, height=h1))
refuted("the radius does not depend on earlier sizes", sizes, lo(lo(want, h1 / 2), h2 / 2) == lo(want, h2 / 2), dict(radius=want, firstHeight=h1, thenHeight=h2))

# ---- Dragging ----
start, w, pw, tx = Ints("start w pw tx")
first, last = -start, pw - start - w
drag = lo(hi(tx, lo(first, last)), hi(first, last))
old = lo(hi(tx, first), last)
inside = lambda d: And(start + d >= 0, start + d + w <= pw)
covers = lambda d: And(start + d <= 0, start + d + w >= pw)
proved("a dragged view stays inside its parent, or covers it", [w > 0, pw > 0], If(w <= pw, inside(drag), covers(drag)))
proved("a drag that needs no limiting is followed exactly", [w > 0, pw > 0, If(w <= pw, inside(tx), covers(tx))], drag == tx)
refuted("a drag that needs no limiting is followed exactly", [w > 0, pw > 0, start == 0, If(w <= pw, inside(tx), covers(tx))], old == tx, dict(width=w, parent=pw, drag=tx, moved=old))
speed, faster = Reals("speed faster")
stretch, squeeze = (lambda s: lo(1 + s / 2, Q(7, 5))), (lambda s: hi(1 - s / 4, Q(3, 5)))
proved("a drag stretches along its direction and squeezes across", [speed >= 0, faster >= speed],
       And(1 <= stretch(speed), stretch(speed) <= Q(7, 5), Q(3, 5) <= squeeze(speed), squeeze(speed) <= 1,
           stretch(faster) >= stretch(speed), squeeze(faster) <= squeeze(speed)))


# ---- State machines: an invariant that holds at the start and survives every action always holds. ----
def machine(name, state, init, actions, invariant):
    """actions: name -> (guard, {variable: new value}); variables left out keep their value."""
    proved(name + " (start)", [init], invariant)
    for action, (guard, new) in actions.items():
        after = substitute(invariant, *[(s, new.get(s, s)) for s in state])
        proved(f"{name} ({action})", [invariant, guard], after)


# One view and the number of its listeners in the window, and all users of the source it is bound to.
attached, bound, has = Bools("attached bound has")
listeners, users, others, api = Ints("listeners users others api")
on = lambda att, bnd: And(att, bnd, api >= 33)
count = lambda cond: If(cond, 1, 0)
connected = lambda att, bnd: {has: on(att, bnd), listeners: listeners - count(has) + count(on(att, bnd)), users: users - count(has) + count(on(att, bnd))}
machine("a listener and a source user exist exactly while attached and bound",
        [attached, bound, has, listeners, users, others],
        And(Not(attached), Not(bound), Not(has), listeners == 0, users == others, others >= 0), {
            "attach": (Not(attached), {attached: BoolVal(True), **connected(True, bound)}),
            "detach": (attached, {attached: BoolVal(False), **connected(False, bound)}),
            "bind": (True, {bound: BoolVal(True), **connected(attached, True)}),
            "unbind": (True, {bound: BoolVal(False), **connected(attached, False)}),
            "other glass comes": (True, {others: others + 1, users: users + 1}),
            "other glass goes": (others > 0, {others: others - 1, users: users - 1}),
        }, And(has == on(attached, bound), listeners == count(has), users == others + count(has), others >= 0))

# 1.1.0 dereferenced the glass in a posted lambda. Search for the shortest run that finds it null.
step = [(Bool(f"glass{i}"), Int(f"posted{i}"), Int(f"act{i}")) for i in range(4)]
run = [step[0][0], step[0][1] == 0]
for (g, q, act), (g2, q2, _) in zip(step, step[1:]):
    run += [0 <= act, act <= 2, If(act == 0, And(g, g2 == g, q2 == q + 1),            # setter posts an update
                                   If(act == 1, And(g, Not(g2), q2 == q),              # detach or resize drops the glass
                                      And(q > 0, g2 == g, q2 == q - 1)))]              # the looper runs the update
refuted("a posted update never meets a missing glass", run, And(*[Implies(act == 2, g) for g, _, act in step[:3]]),
        {f"step{i + 1}(0=set,1=detach,2=run)": step[i][2] for i in range(3)})

# Is the recording what the source looks like now? `seen` is the content version it was taken from.
content, seen = Ints("content seen")
dirty, stale, layered = Bools("dirty stale layered")
fresh = Or(dirty, stale, layered, seen == content)
noticed = Or(stale, dirty, layered)
machine("a change of the source is never missed", [content, seen, dirty, stale, layered], And(stale, content >= 0), {
    "source changes": (True, {content: content + 1, dirty: BoolVal(True)}),
    "someone else draws the source or, in software, a parent": (True, {dirty: BoolVal(False), stale: BoolVal(True)}),
    "a glass records a source around this one": (True, {dirty: BoolVal(False), stale: Or(stale, dirty)}),
    "LiquidGlassView.invalidate()": (True, {stale: BoolVal(True)}),
    "layer is built": (layered, {dirty: BoolVal(False)}),
    "layer is added": (True, {layered: BoolVal(True)}),
    "frame with the glass shown": (True, {seen: If(noticed, content, seen), stale: BoolVal(False), dirty: BoolVal(False)}),
    "frame with the glass hidden": (True, {stale: noticed, dirty: BoolVal(False)}),
}, fresh)
proved("a drawn frame shows the current source", [fresh], If(noticed, content, seen) == content)
# Two known gaps, where Android clears the flag without a trace before the next frame. They hide a change
# until the one after it, or until LiquidGlassView.invalidate() is called.
gap = dict(content=content, seen=seen)
refuted("a parent's layer built and removed within one frame is noticed", [layered, fresh, Not(dirty), Not(stale)],
        substitute(fresh, (layered, BoolVal(False))), gap, version="current")
refuted("a parent drawn by hand to a hardware canvas is noticed", [dirty, fresh, Not(stale), Not(layered)],
        substitute(fresh, (dirty, BoolVal(False))), gap, version="current")

print(f"\n{sum(results)} of {len(results)} as expected")
sys.exit(not all(results))
