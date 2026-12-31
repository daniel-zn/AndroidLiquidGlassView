#!/usr/bin/env python3
"""Machine-checked invariants of the glass. Run: pip install z3-solver && python3 invariants.py

Each invariant is put to Z3 for the current code, where it must hold for every input, and where
the code used to violate it also for version 1.1.0, where Z3 must find a counterexample.

What this does not cover: the formulas are transcribed from the code by hand. Shader maths is
proved over the reals, not over GPU floats. Z3 knows no powers and exponentials, so these are
variables with the few properties that matter, which are stated where they are introduced. The state machines model the documented behaviour of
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
hw, hh, r, ax, ay, amount = Reals("hw hh r ax ay amount")
glass = [hw >= Q(1, 2), hh >= Q(1, 2), r >= 0, 0 <= ax, ax <= hw, 0 <= ay, ay <= hh]


def hypot(name, x, y):
    """A fresh variable constrained to be sqrt(x^2 + y^2)."""
    n = Real(name)
    return n, [n >= 0, n * n == x * x + y * y]


old_corner, old_def = hypot("corner", hi(ax - (hw - r), 0), hi(ay - (hh - r), 0))
old_sd = old_corner + lo(hi(ax - (hw - r), ay - (hh - r)), 0) - r
fit = lo(r, lo(hw, hh))  # Path and Outline shrink an oversized radius to fit
kx, ky = ax - (hw - fit), ay - (hh - fit)
refuted("the shader's edge is the edge of the clip", glass + old_def + [r <= hh],
        (old_sd <= 0) == Or(kx <= 0, ky <= 0, kx * kx + ky * ky <= fit * fit), dict(halfWidth=hw, halfHeight=hh, radius=r, x=ax, y=ay))

# Corners are quarters of a superellipse: with u = a / reach > 0 and f = ux^e + uy^e, the shader returns
# (root - 1) * reach * f / (root * |v|) where root = f^(1/e) and v = u^(e-1), and the clip keeps f <= 1.
reach, half, f, root, vlen = Reals("reach half f root vlen")
power = [reach > 0, f > 0, root > 0, vlen > 0, (root <= 1) == (f <= 1)]
proved("the shader's edge is the edge of the clip", power, ((root - 1) * reach * f / (root * vlen) <= 0) == (f <= 1))
ux, uy, len_u = Reals("ux uy len_u")
circle = [reach > 0, ux > 0, uy > 0, len_u > 0, len_u * len_u == ux * ux + uy * uy]  # e = 2: v = u, f = |u|^2, root = |u|
proved("round corners have the exact distance", circle, (len_u - 1) * reach * (len_u * len_u) / (len_u * len_u) == (len_u - 1) * reach)
fits = [0 < r, r <= half, reach == lo(Q(1528, 1000) * r, half)]
proved("a corner fits its glass and is never smaller than its radius", fits, And(r <= reach, reach <= half))
# The exponent is -ln 2 / ln(1 - (1 - sqrt(1/2)) * r / reach). It is 2 for q = sqrt(1/2) and grows with q.
q, half_root = Reals("q half_root")
proved("corners are at least as full as a circle", fits + [half_root > 0, half_root * half_root == Q(1, 2), q == 1 - (1 - half_root) * r / reach],
       And(half_root <= q, q < 1))

# Bend: x = max(1 - depth / bevel, 0), moved by bend * (1 - sqrt(1 - 0.98 x^2)) inwards.
x, bend_root, depth, bevel, bend = Reals("x bend_root depth bevel bend")
profile = [bevel > 0, depth >= 0, bend >= 0, x == hi(1 - depth / bevel, 0), bend_root >= 0, bend_root ** 2 == 1 - Q(98, 100) * x * x]
proved("the bend is defined everywhere", [bevel > 0, depth >= 0, x == hi(1 - depth / bevel, 0)], And(0 <= x, x <= 1, 1 - Q(98, 100) * x * x > 0))
proved("a pixel never moves further than the offset", profile, And(0 <= 1 - bend_root, 1 - bend_root < 1))
proved("by default, light from the rim comes from inside the glass", profile + [half > 0, bevel <= Q(2, 5) * half, bend <= Q(4, 5) * half, depth < bevel],
       And(depth + bend * (1 - bend_root) >= 0, depth + bend * (1 - bend_root) <= 2 * half))

# Direction of the bend: away from the centre of the corner, or the nearer axis, with the sign of the side.
px, py = Reals("px py")
sign = lambda v: If(v > 0, 1, If(v < 0, -1, 0))
side = lambda v: If(v < 0, -1, 1)
gx, gy = mag(px) - (hw - amount), mag(py) - (hh - amount)  # amount stands for the radius of the normals here
axis = If(gx >= gy, 1, 0)
inner = [hw >= 1, hh >= 1, mag(px) <= hw, mag(py) <= hh, amount >= 30, amount <= hw, amount <= hh, gx < 0, gy < 0]
unit = lambda g: (g(px) * axis) ** 2 + (g(py) * (1 - axis)) ** 2 == 1
proved("no seam on the centre lines", inner, unit(side))
refuted("no seam on the centre lines", inner, unit(sign), dict(x=px, y=py, halfWidth=hw, halfHeight=hh))

# ---- Merging. sd1 and sd2 are the distances to two shapes, dot is that of their normals. ----
sd1, sd2, neck, dot, gap, along = Reals("sd1 sd2 neck dot gap along")
facing = [neck >= 0, -1 <= dot, dot <= 1]
k = hi(neck * (1 - dot), Q(1, 1000))
h = hi(k - mag(sd1 - sd2), 0) / k
union = lo(sd1, sd2) - h * h * k / 4
weight = If(sd2 < sd1, 1 - h / 2, h / 2)
proved("a merged glass contains its parts, and exceeds them by at most half the spacing", facing,
       And(union <= lo(sd1, sd2), union >= lo(sd1, sd2) - hi(neck / 2, Q(1, 4000)), 0 <= weight, weight <= 1))
proved("shapes further apart than twice the spacing keep their outline", facing + [mag(sd1 - sd2) >= hi(2 * neck, Q(1, 1000))], union == lo(sd1, sd2))
proved("edges that point the same way just overlap", facing + [dot == 1], union >= lo(sd1, sd2) - Q(1, 4000))
# A point between two edges that face each other, `along` away from the middle of the gap.
between = [neck >= Q(1, 2000), gap >= 0, dot == -1, sd1 == gap / 2 + along, sd2 == gap / 2 - along, mag(along) <= gap / 2]
proved("glasses closer than the spacing are connected", between + [gap <= neck], union <= 0)
proved("glasses further apart than the spacing are not", between + [gap > neck, along == 0], union > 0)
smooth = lambda v: (lambda c: c * c * (3 - 2 * c))(lo(hi((v + 1) / 2, 0), 1))
blend = smooth((sd1 - sd2) / hi(neck, 4))
proved("a glass keeps its own material unless another one is near", [neck >= 0, sd1 <= 0, sd2 >= hi(neck, 4)], blend == 0)

# ---- How far inside a glass looks at its edge: at the share x of the bevel from its inner end. ----
bevel, bend, x, steep, longest = Reals("bevel bend x steep longest")
lens = [bevel > 0, bend > 0, 0 <= x, x <= 1, steep >= 0, steep * steep == 1 - Q(98, 100) * x * x, longest > 0, longest * longest == bevel * bevel / Q(98, 100) + bend * bend]
proved("the edge shows nothing from closer than the visible depth", lens, bevel * (1 - x) + bend * (1 - steep) >= bevel + bend - longest)

# ---- Clear glass. A ray comes from above to a surface that is tilted by an angle with this sine and cosine, and
# goes on at the sine divided by the index. The shift is the tangent of the difference, times the height. ----
si, co, index, in_si, in_co, other_si, other_co, tilt, rise, most_tan = Reals("si co index in_si in_co other_si other_co tilt rise most_tan")
ray = [0 <= si, 0 < co, si * si + co * co == 1, Q(128, 100) <= index, index <= Q(172, 100), in_si * index == si, 0 <= in_co, in_co * in_co == 1 - in_si * in_si]
proved("light always gets into the glass", ray, And(0 <= in_si, in_si < 1, in_co > 0, co * in_co + si * in_si > 0))
proved("the edge only bends light inwards", ray, si * in_co - co * in_si >= 0)
proved("and by less than the glass is wide, by default", [half > 0, 0 <= x, x <= 1, depth == (1 - x) * bevel, bevel > 0, bevel <= Q(8, 10) * half, 0 <= bend, bend <= Q(55, 100) * half,
                                                       0 <= tilt, tilt <= Q(14, 10), 0 <= rise, rise <= 1], depth + bend * Q(836, 1000) * (1 + Q(83, 100) * rise) * tilt < 2 * half)
proved("for which the tangent is below 1.4", ray + [most_tan > 0, most_tan * most_tan == index * index - 1], And(si * in_co - co * in_si <= most_tan * (co * in_co + si * in_si), most_tan < Q(14, 10)))
# Of two colours, the one with the higher index goes on at the smaller sine, other_si. Cross-multiplied, the
# difference of their tangents is the sine of the angle between them.
apart = [0 <= other_si, other_si <= in_si, in_si < 1, in_co > 0, other_co > 0, in_co * in_co == 1 - in_si * in_si, other_co * other_co == 1 - other_si * other_si]
proved("violet bends at least as much as red", apart, in_si * other_co - other_si * in_co >= 0)
proved("which is what the shader calculates", [si * si + co * co == 1], (si * other_co - co * other_si) * (co * in_co + si * in_si) - (si * in_co - co * in_si) * (co * other_co + si * other_si)
       == in_si * other_co - other_si * in_co)
split, spread = Reals("split spread")  # how far the colours are apart, and neighbouring pixels
for rays in range(1, 13):
    places = [(Q(2 * i + 1, 2 * rays) - Q(1, 2)) * (split + spread) for i in range(rays)]
    reached = lambda centre, width: Or(*[mag(at - centre * split) < width * split + spread / 2 + Q(1, 100) for at in places])
    proved(f"every colour gets some light, {rays} of 12 rays", [split >= 0, spread >= 0], And(reached(-Q(33, 100), Q(36, 100)), reached(0, Q(33, 100)), reached(Q(33, 100), Q(36, 100))))
total = split + spread + Q(99, 100)
number = Int("number")
proved("rays are at most a pixel apart unless they are used up", [split >= 0, spread >= 0, number >= total, number < total + 1, number <= 12], split + spread <= number)
proved("nothing is spent on what is not bent", [split == 0, spread == 0, number >= total, number < total + 1], number == 1)
first_w, more_w, flat_c = Reals("first_w more_w flat_c")
proved("clear glass keeps flat colours", [first_w > 0, more_w >= 0], (first_w * flat_c + more_w * flat_c) / (first_w + more_w) == flat_c)
shone = Function("shone", RealSort(), RealSort())
up, sideways, facing = Reals("up sideways facing")
proved("reflections begin with nothing", [up == 1, sideways == 0], And((1 - up) * (1 - up) == 0,
       shone(Q(42, 100) * sideways * facing + Q(9075, 10000) * up) + shone(Q(9075, 10000) * up - Q(42, 100) * sideways * facing) / 2 - Q(3, 2) * shone(Q(9075, 10000)) == 0))

# ---- The layout of the backdrop: colours in the top left corner, then the blurred source. ----
node_w, size_w, src, src_w, margin, shapes, cap = Ints("node_w size_w src src_w margin shapes cap")
tap = Real("tap")
layout = [size_w >= 1, margin >= 9, node_w == size_w + 2 * margin]
for coarse in (1, 2, 4):  # a pixel of the blurred copy covers that many of the source
    grid = layout + [src_w >= coarse]
    whole = src_w / coarse * coarse
    start_b = lo(hi(margin - src, 8) + 0.5, node_w - 0.5)
    end_b = hi(lo(margin - src + whole, node_w) - 0.5, start_b)
    sample = lo(hi(tap, start_b), end_b)
    first_px = lo(hi((src - margin) / coarse, 0), hi(src_w / coarse - 1, 0))
    count_px = hi(lo(-(-(src - margin + node_w) / coarse), src_w / coarse) - first_px, 1)
    proved(f"every sample is inside the backdrop and never hits the average colours, 1/{coarse}", grid, And(sample >= 8.5, sample <= node_w - 0.5))
    proved(f"the blurred copy has nothing but the source on it, 1/{coarse}", grid, And(first_px >= 0, count_px >= 1, (first_px + count_px) * coarse <= src_w))
    proved(f"every sample is on the blurred copy, 1/{coarse}", grid + [margin - src + whole > 8, margin - src < node_w],
           And(sample >= margin - src + first_px * coarse + 0.5, sample <= margin - src + (first_px + count_px) * coarse - 0.5))
    proved(f"the blurred copy is hardly larger than the backdrop, 1/{coarse}", grid, count_px * coarse <= node_w + 2 * (coarse - 1))
    proved(f"what is on the source is sampled there, 1/{coarse}", grid + [src >= 0, src + size_w <= src_w, tap >= margin + 0.5, tap <= margin + size_w - 0.5], mag(sample - tap) < coarse)
refuted("the blurred copy has nothing but the source on it", [src_w >= 4, src == 0, margin == 9, size_w == src_w], -(-src_w / 4) * 4 <= src_w, dict(width=src_w), version="draft")
size, off, tap2 = Reals("size off tap2")
refuted("every sample is inside the glass", [size == 144, off == -210, tap2 == Q(1, 2) - off, Q(1, 2) <= size],
        And(tap2 >= 0, tap2 <= size), dict(height=size, offset=off, sampledRow=tap2))
capacities = Or(*[And(shapes == n, cap == next(c for c in (1, 2, 4, 8, 16) if c >= n)) for n in range(1, 17)])
least = lambda m, extra: m >= hi(9, extra)
proved("the average colour of every glass has a place", [capacities, size_w >= 1, node_w == size_w + 2 * margin, least(margin, (8 * cap - size_w + 1) / 2)], 8 * shapes <= node_w)
refuted("the average colour of every glass has a place", [capacities, size_w >= 1, node_w == size_w + 2 * margin, margin == 9], 8 * shapes <= node_w,
        dict(glasses=shapes, width=size_w), version="draft")

room, blur, dpx = Reals("room blur dpx")
proved("clear glass reflects nothing that is not there", [room >= 0, blur >= 0, dpx > 0, 0 <= x, x <= 1, depth >= 0, tap == margin + depth - (10 * dpx * x + depth), margin >= room * dpx + Q(12, 10) * blur + 10 * dpx + 9],
       tap >= 9)

# ---- What a glass draws beyond its own size. All lengths in px, dp is the density. ----
dp, width, swell, s, lean, radius, offset, normal_y, dist = Reals("dp width swell s lean radius offset normal_y dist")
gain, beyond, limit, root, budding, moved = Reals("gain beyond limit root budding moved")
motion = [dp > 0, width >= 1, -1 <= swell, swell <= Q(11, 10), 0 <= s, s <= 1, mag(lean) <= 4 * dp]
swollen = 1 + swell * lo(13 * dp / width, Q(17, 100)) + gain * lo(20 * dp / width, Q(1, 4))
stretched = 1 + s * lo(Q(1, 2), 24 * dp / width)
out = (width * swollen * stretched - width) / 2
proved("a glass never moves out of the room it has", motion + [gain == 0], out + mag(lean) <= 26 * dp)
refuted("a glass never moves out of the room it has", [dp > 0, width >= 1, gain == 0, swell == Q(11, 10), s == 1, lean == 4 * dp],
        out + mag(lean) <= 23 * dp, dict(density=dp, width=width), version="draft")
proved("what goes too far stays below its limit", [beyond >= 0, limit > 0, root > 0, root * root == beyond * beyond + limit * limit],
       And(beyond * limit / root >= 0, beyond * limit / root <= limit, beyond * limit / root <= beyond))
parted = [0 <= budding, budding <= 8 * dp, 0 <= moved, moved <= 6 * dp]
proved("glasses that part or join stay in their room", motion + parted + [-1 <= gain, gain <= 1], out + mag(lean) + budding + moved <= (26 + 30) * dp)
proved("the same without touch", [dp > 0, width >= 1, swell == 0, s == 0, -1 <= gain, gain <= 1] + parted, out + budding + moved <= 30 * dp)
proved("a glass always has a size", motion + [-1 <= gain, gain <= 1], And(swollen > 0, stretched > 0))
proved("stretching keeps the area", [s >= 0, s <= 1, width >= 1, dp > 0], stretched * (1 / stretched) == 1)
soft = hi(1 - hi(dist - normal_y * offset, 0) / radius, 0)
proved("the shadow ends before the edge of what is drawn", [radius > 0, offset >= 0, -1 <= normal_y, normal_y <= 1, dist > radius + offset], soft == 0)
# The shadow has a node of its own, where a pixel covers 4 x 4. It is scaled up, which blends over one more of them.
wide, coarse_margin, coarse_w = Ints("wide coarse_margin coarse_w")
reach_out = Real("reach_out")
coarse_node = [wide >= 1, reach_out > 0, coarse_margin - 4 >= reach_out, coarse_w == (wide + 2 * coarse_margin) / 4 + 1]
proved("the shadow fits its node", coarse_node, And(coarse_margin - reach_out >= 4, 4 * coarse_w - coarse_margin >= wide + reach_out + 4))
pixel, glass_margin = Reals("pixel glass_margin")
proved("shadow and glass agree on where they are", [], (4 * pixel + (glass_margin - coarse_margin)) - glass_margin == 4 * pixel - coarse_margin)
inside_glass = lo(hi(Q(3, 2) + dist / 8, 0), 1)
proved("the shadow is whole around the glass and absent below its middle", [], And(Implies(dist >= -4, inside_glass == 1), Implies(dist <= -12, inside_glass == 0)))
line = lo(hi(Q(1, 2) + Q(6, 10) * dp - hi(dist, 0), 0), 1)
proved("the outline has faded out where drawing stops", [dp > 0, dist > Q(6, 10) * dp + 1], line == 0)
refuted("the outline has faded out where drawing stops", [dp == 4, dist > Q(101, 100)], line == 0, dict(distance=dist), version="draft")

# ---- Colours, premultiplied. ----
taps = [(2, 0, 0, 1), (2, 1, 0, 1), (2, 2, 0, 1), (0, 2, 0, 1), (0, 2, Q(7, 3), 1), (0, 0, Q(7, 3), 1), (1, 0, Q(7, 3), 1)]
c = Reals("c0 c1 c2 c3")
proved("dispersion keeps flat colours", [], And(*[Sum([t[i] * c[i] for t in taps]) / 7 == c[i] for i in range(4)]))

rgb, alpha, tint, t, veil, contrast = Reals("rgb alpha tint t veil contrast")
colour = [0 <= rgb, rgb <= alpha, alpha <= 1, 0 <= tint, tint <= 1, 0 <= t, t <= 1]
mix = lambda a, b, share=t: a * (1 - share) + b * share
valid = lambda value, a: And(0 <= value, value <= a, a <= 1)
clamp = lambda value, a: lo(hi(value, 0), a)
proved("veil, tint and highlight yield a valid colour", colour, valid(mix(rgb, tint), mix(alpha, 1)))
proved("light from around yields a valid colour", colour, valid(mix(rgb, tint * alpha), alpha))
filtered, body = rgb * (1 - t + t * tint) + (1 - alpha) * t / 2 * tint, alpha + (1 - alpha) * t / 2
proved("coloured glass yields a valid colour", colour, valid(filtered, body))
glint, level, away, focus = Reals("glint level away focus")
proved("gathered light yields a valid colour", colour + [0 <= glint, glint <= 1, 0 <= level, level <= 1, focus == glint * (4 * level * (1 - level)) * tint, focus <= away, away <= 1],
       valid(focus + rgb * (1 - away), away + alpha * (1 - away)))
refuted("tinting yields a valid premultiplied colour", colour, mix(rgb, tint) <= alpha, dict(rgb=rgb, alpha=alpha, tint=tint, amount=t))
raw, cover, dark = Reals("raw cover dark")
proved("whatever else happens, the result is a valid colour", [0 <= alpha, alpha <= 1], valid(clamp(raw, alpha), alpha))
proved("the edge of the glass mixes with the shadow to a valid colour", colour + [0 <= cover, cover <= 1, 0 <= dark, dark <= 1],
       valid(rgb * cover + tint * Q(45, 100) * dark * (1 - cover), alpha * cover + dark * (1 - cover)))
cr, cg, cb = Reals("cr cg cb")
bright = lambda x, y, z: Q(2126, 10000) * x + Q(7152, 10000) * y + Q(722, 10000) * z
dr, dg, db = (clamp(v, alpha) for v in (cr, cg, cb))
more = hi(bright(cr - dr, cg - dg, cb - db), 0)
proved("colours that can be shown stay as they are", [0 <= alpha, alpha <= 1] + [And(0 <= v, v <= alpha) for v in (cr, cg, cb)], And(dr + more == cr, dg + more == cg, db + more == cb))
proved("a colour beyond that keeps its brightness while there is room", [0 <= alpha, alpha <= 1], bright(dr + more, dg + more, db + more) == hi(bright(cr, cg, cb), bright(dr, dg, db)))
# Content over glass: own * darker, or own + share * (1 - own), whose luminances are these.
own_y, behind, white_y, both_y, share, root_y, dim = Reals("own_y behind white_y both_y share root_y dim")
wanted = 3 * behind - Q(5, 100)
channels = [And(0 <= v, v <= 1) for v in (cr, cg, cb)] + [own_y == bright(cr * cr, cg * cg, cb * cb), white_y == bright((1 - cr) * (1 - cr), (1 - cg) * (1 - cg), (1 - cb) * (1 - cb)),
                                                             both_y == bright(cr * (1 - cr), cg * (1 - cg), cb * (1 - cb))]
after = own_y + 2 * share * both_y + share * share * white_y
proved("the formula is the luminance of a mix with white", channels, after == bright(*[(v + share * (1 - v)) * (v + share * (1 - v)) for v in (cr, cg, cb)]))
quadratic = [white_y > 0, both_y >= 0, root_y >= 0, root_y * root_y == both_y * both_y + white_y * (wanted - own_y), share * white_y == root_y - both_y]
proved("lighter content reaches a contrast of 3 exactly", quadratic + [wanted >= own_y], And(share >= 0, after == wanted))
proved("that takes no more than white if white is enough", quadratic + [wanted >= own_y, own_y + 2 * both_y + white_y == 1, wanted <= 1], share <= 1)
proved("darker content reaches a contrast of 3", [own_y > 0, dim >= 0, dim * dim * own_y == behind / 3 - Q(5, 100)], (dim * dim * own_y + Q(5, 100)) * 3 == behind)
proved("white has a contrast of at least 2.8 on any dark glass", channels + [bright(cr, cg, cb) <= Q(44, 100)], Q(105, 100) >= Q(28, 10) * (bright(cr * cr, cg * cg, cb * cb) + Q(5, 100)))
proved("more contrast never makes the glass less covering", [Or(veil == 0, veil == Q(3, 10), veil == Q(56, 100)), 0 <= contrast, contrast <= 1],
       And(veil <= veil + (Q(92, 100) - veil) * contrast, veil + (Q(92, 100) - veil) * contrast <= 1))
luma, preferred, only, turn = Reals("luma preferred only turn")
turning = lambda at: smooth((luma - at + Q(6, 100)) / Q(12, 100) * 2 - 1)
day = mix(turning(turn), preferred, only)
proved("the glass is light over light and dark over dark content", [0 <= luma, luma <= 1, only == 0, Or(turn == Q(44, 100), turn == Q(6, 10))],
       And(0 <= day, day <= 1, Implies(luma >= turn + Q(6, 100), day == 1), Implies(luma <= turn - Q(6, 100), day == 0)))
# The tint of clear glass, over a grey. White content turns black where the day goes from 0.12 to 0.28, all at the turn 0.6.
dawn = Real("dawn")
amount = Q(3, 10) * mix(Q(118, 100), 1, dawn)
tinted = mix(luma, mix(Q(1057, 10000), 1, dawn), amount)
grey = [0 <= luma, luma <= 1, dawn == turning(Q(6, 10))]
proved("dark clear glass is at most 35.4% darker and hardly any lighter than what is behind it", [0 <= luma, luma <= 1, dawn == 0], And(tinted >= luma * Q(646, 1000), tinted <= luma + Q(38, 1000)))
proved("clear glass over white stays white", grey + [luma == 1], tinted == 1)
proved("clear glass over black stays almost black", grey + [luma == 0], tinted <= Q(4, 100))
# The luminance is x ** 2.4 with x = (c + 0.055) / 1.055. As x ** 0.4 is concave, it is below its tangent at 0.47 and
# above its chord from 0.4 to 1.
assert 0.47 ** 0.4 < 0.74 and 0.4 ** 0.4 > 0.693
linear = (tinted + Q(55, 1000)) / Q(1055, 1000)
at_most, at_least = linear * linear * Q(74, 100) * (Q(6, 10) + Q(4, 10) * linear / Q(47, 100)), linear * linear * (Q(693, 1000) + (linear - Q(4, 10)) * Q(307, 600))
proved("white content on clear glass has a contrast of 4.5", grey + [dawn <= Q(12, 100)], Q(105, 100) >= Q(45, 10) * (at_most + Q(5, 100)))
proved("black content on clear glass has a contrast of 4.5", grey + [dawn >= Q(28, 100)], And(linear >= Q(4, 10), linear <= 1, at_least + Q(5, 100) >= Q(45, 10) * Q(5, 100)))
refuted("white content on clear glass has a contrast of 4.5", grey + [dawn <= Q(42, 100)], Q(105, 100) >= Q(45, 10) * (at_least + Q(5, 100)), dict(brightness=luma), version="draft")
bare = (luma + Q(55, 1000)) / Q(1055, 1000)
refuted("so it has without a tint", grey + [dawn <= Q(12, 100), bare >= Q(4, 10)], Q(105, 100) >= Q(45, 10) * (bare * bare * (Q(693, 1000) + (bare - Q(4, 10)) * Q(307, 600)) + Q(5, 100)), dict(brightness=luma), version="9668889")

# ---- Springs. The step uses fade = exp(-decay t), cos and sin of swing t. ----
x0, v0, decay, swing = Reals("x0 v0 decay swing")
f1, c1, s1, f2, c2, s2 = Reals("f1 c1 s1 f2 c2 s2")
def step_x(x, v, fd, co, si): return fd * (x * co + (v + decay * x) / swing * si)
def step_v(x, v, fd, co, si): return fd * (v * co - (decay * ((v + decay * x) / swing) + swing * x) * si)
one = (f1, c1, s1)
both = (f1 * f2, c1 * c2 - s1 * s2, s1 * c2 + c1 * s2)  # exp and the angle sums of cos and sin
proved("a spring gets to the same place at any frame rate", [swing > 0],
       And(step_x(step_x(x0, v0, *one), step_v(x0, v0, *one), f2, c2, s2) == step_x(x0, v0, *both),
           step_v(step_x(x0, v0, *one), step_v(x0, v0, *one), f2, c2, s2) == step_v(x0, v0, *both)))
# Its derivative at 0, from exp' = -decay, cos' = 0 and sin' = swing, is that of a damped spring.
push = (v0 + decay * x0) / swing
proved("a spring obeys its equation", [swing > 0],
       And(-decay * x0 + push * swing == v0,
           -decay * v0 - (decay * push + swing * x0) * swing == -2 * decay * v0 - (decay ** 2 + swing ** 2) * x0))
proved("a spring only loses energy", [swing > 0, decay > 0], v0 * (-2 * decay * v0 - (decay ** 2 + swing ** 2) * x0) + (decay ** 2 + swing ** 2) * x0 * v0 <= 0)

# ---- Controls ----
total, lens, place = Reals("total lens place")
centre = lambda p: lens / 2 + p * (total - lens)
position = lambda at: lo(hi((at - centre(0)) / hi(centre(1) - centre(0), 1), 0), 1)
track = [lens > 0, total >= lens + 1, 0 <= place, place <= 1]
proved("a lens stays where it is grabbed, and within the track", track,
       And(position(centre(place)) == place, centre(place) - lens / 2 >= 0, centre(place) + lens / 2 <= total))
tab, tabs = Ints("tab tabs")
proved("a dragged tab lens lands on a tab", [tabs >= 1, 0 <= place, place <= 1, tab == ToInt(place * (tabs - 1) + Q(1, 2))], And(0 <= tab, tab < tabs))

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
stretch = lambda v: v / (v + 500)
proved("a faster drag stretches more, but never beyond the limit", [speed >= 0, faster >= speed],
       And(0 <= stretch(speed), stretch(speed) < 1, stretch(faster) >= stretch(speed)))

# ---- State machines: an invariant that holds at the start and survives every action always holds. ----
def machine(name, state, init, actions, invariant):
    """actions: name -> (guard, {variable: new value}); variables left out keep their value."""
    proved(name + " (start)", [init], invariant)
    for action, (guard, new) in actions.items():
        after = substitute(invariant, *[(s, new.get(s, s)) for s in state])
        proved(f"{name} ({action})", [invariant, guard], after)


# One view and the number of its listeners in the window, and all users of the source it is bound to.
attached, bound, has, nested = Bools("attached bound has nested")
listeners, users, others, api = Ints("listeners users others api")
on = lambda att, bnd: And(att, bnd, api >= 33, Not(nested))  # a container draws the glasses in it
count = lambda cond: If(cond, 1, 0)
connected = lambda att, bnd: {has: on(att, bnd), listeners: listeners - count(has) + count(on(att, bnd)), users: users - count(has) + count(on(att, bnd))}
machine("a listener and a source user exist exactly while attached and bound",
        [attached, bound, has, nested, listeners, users, others],
        And(Not(attached), Not(bound), Not(has), listeners == 0, users == others, others >= 0), {
            "attach": (Not(attached), {attached: BoolVal(True), **connected(True, bound)}),
            "detach": (attached, {attached: BoolVal(False), **connected(False, bound)}),
            "moves into or out of a container": (Not(attached), {nested: Not(nested)}),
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
    "a glass on the source changes, without a trace": (True, {content: content + 1, stale: BoolVal(True)}),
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

# Forming and dissolving. The spring either comes closer or, last, arrives exactly at its target.
value, target, moved = Reals("value target moved")
visible = Bool("visible")
settles = lambda v, to: {value: v, target: to, visible: If(And(v == 0, to == 0), False, visible)}  # onDissolved()
machine("a glass is hidden once it has dissolved, and whole once it has formed", [value, target, visible],
        And(visible, value == 1, target == 1), {
            "materialize": (True, {value: If(visible, value, 0), target: RealVal(1), visible: BoolVal(True)}),
            "dematerialize": (visible, settles(value, RealVal(0))),
            "setVisibility(VISIBLE)": (True, {value: RealVal(1), target: RealVal(1), visible: BoolVal(True)}),
            "setVisibility(INVISIBLE)": (True, {value: RealVal(1), target: RealVal(1), visible: BoolVal(False)}),
            "frame": (And(value != target, moved != target), settles(moved, target)),
            "last frame, or detached": (True, settles(target, target)),
        }, And(Or(target == 0, target == 1), Implies(And(visible, value == target), value == 1), Implies(And(value == 0, target == 0), Not(visible))))

print(f"\n{sum(results)} of {len(results)} as expected")
sys.exit(not all(results))
