package dev.hyperears.motion

import dev.hyperears.integration.HeadsetShape

/** Procedural solids in object space. The second earpiece mirrors the geometry, not the lighting. */
internal object ClipScene {
    val vertex = """#version 300 es
        void main() {
            vec2 v = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
            gl_Position = vec4(v * 2.0 - 1.0, 0.0, 1.0);
        }
    """

    // Specialize the distance field once at compilation, outside the per-pixel march loop.
    fun fragment(shape: HeadsetShape, transparent: Boolean) = """#version 300 es
        #define ${shape.name} 1
        ${if (transparent) "#define TRANSPARENT 1" else ""}
        #if defined(OVER_EAR) || defined(NECKBAND)
        #define BAND 1
        #endif
        precision highp float;
        uniform sampler2D palette;
        #ifdef TRANSPARENT
        uniform sampler2D artwork;
        uniform vec3 rest;
        #endif
        uniform vec3 pose; // yaw, roll, pitch
        uniform float edge;
        uniform float zoom;
        uniform float ear; // -1 left, 1 right, 0 combined
        out vec4 pixel;

        mat2 turn(float a) { return mat2(cos(a), sin(a), -sin(a), cos(a)); }

        float smin(float a, float b, float k) {
            float h = max(k - abs(a-b), 0.0);
            return min(a, b) - h*h/(4.0*k);
        }

        float rod(vec3 p, vec3 a, vec3 b, float r) {
            vec3 ba = b-a, pa = p-a;
            return length(pa-ba*clamp(dot(pa,ba)/dot(ba,ba),0.,1.))-r;
        }

        #ifdef OVER_EAR
        // Local cup axis tilts inward at the bottom of the yoke.
        vec3 cupSpace(vec3 p) {
            p.x = abs(p.x);
            p -= vec3(.436,-.379,0.);
            p.xy = turn(.440)*p.xy;
            return p;
        }

        const vec2 BAND_OFFSET = vec2(-.017,.011);
        const float PERSPECTIVE = .174;

        vec2 headband(vec3 p) {
            return vec2(p.x,.934*max(0.,p.y-.065));
        }

        float yoke(vec3 p, float arc) {
            float strap = length(vec2(arc-.691,max(0.,abs(p.z)-.076)))-.055;
            return strap + .010*(1.-smoothstep(-.116,.13,p.y));
        }
        #endif

        float shell(vec3 p) {
        #ifdef OVER_EAR
            vec3 q = cupSpace(p);
            float radial = length(q.yz*vec2(.864,1.));
            vec2 pad = vec2((q.x+.099)*.92,radial-.263);
            float cushion = length(pad)-.107;
            // The outer shell bows slightly in the middle and bevels into the trim ring.
            float r2 = min(radial*radial,.124);
            float face = q.x + (.21 + 1.84*r2)*r2;
            float disk = length(max(vec2(abs(face-.086)-.089,radial-.256),0.))-.092;
            // The curve adds a radial slope. Shorten steps near the bevel to avoid crossing it.
            float outer = smin(disk*.84,cushion,.009);
            float arc = length(headband(p));
            float lining = length(vec2(arc-.656,max(0.,abs(p.z)-.076)))-.055;
            float strap = min(yoke(p,arc),max(lining,.511-p.y));
            return smin(outer,max(strap,-p.y-.240),.010);
        #elif defined(NECKBAND)
            vec3 q = vec3(abs(p.x),p.y,p.z);
            float wire = length(q.xy*vec2(1.-.026*q.y-.211*q.y*q.y,.799));
            float cable = max(length(vec2(wire-.629,p.z))-.019,p.y-.515);
            float button = rod(p,vec3(-.612,-.169,0.),vec3(-.622,.079,0.),.054);
            float bud = length((q-vec3(.312,.671,0.))*vec3(.878,1.,1.))-.131;
            float tip = length(q-vec3(.175,.608,.055))-.106;
            float end = rod(q,vec3(.430,.633,0.),vec3(.515,.485,0.),.034);
            return min(min(cable,button),min(tip,smin(bud,end,.031)));
        #elif defined(CLIP)
            // Flexible bridge with a straight section and a thicker sleeve at either end.
            vec3 q = p - vec3(.057, .097, 0.);
            float u = p.y;
            float radius = .070 + .032 * (1.-smoothstep(-.180, .160, u));
            float band = length(vec2(length(vec2(q.x,max(q.y,0.)))-.471,q.z)) - radius;
            band = max(band, -.290-u);
            vec3 back = p - vec3(-.378,-.231,0.);
            float pod = length(back*vec3(1.,.640,1.08)) - .262;
            vec3 front = p - vec3(.454,-.339,0.);
            float speaker = length(front) - .249;
            return smin(smin(pod,band,.113),speaker,.058);
        #elif defined(HOOK)
            vec3 q = p-vec3(.106,.123,0.);
            q.xy = turn(-.852)*q.xy;
            // Elliptical sweep continuing into the forward-facing grille.
            vec2 arc = vec2(q.x*.792,q.y);
            float t = clamp(atan(arc.y,arc.x),-.75,3.105);
            if (arc.x < 0. && arc.y < 0.) t = 3.105;
            float arch = length(vec3(arc-.454*vec2(cos(t),sin(t)),p.z))-.059;
            vec3 b = p-vec3(-.340,-.410,0.);
            b.xy = turn(-.282)*b.xy;
            float back = length(b*vec3(1.,.512,1.))-.167;
            float vent = rod(p,vec3(.552,.106,0.),vec3(.421,-.247,0.),.147);
            return smin(arch,min(back,vent),.072);
        #elif defined(RING)
            float rear = length(p-vec3(-.112,.159,0.))-.472;
            vec3 q = p-vec3(.351,-.277,.101);
            float ring = length(vec2(length(q.xy)-.251,q.z))-.098;
            return smin(rear,ring,.123);
        #elif defined(BEAN)
            // Project onto a circular arc so the rounded end caps meet it tangentially.
            vec2 radial = vec2(.531-p.x,p.y+.054);
            float a = clamp(atan(radial.y,radial.x),-.710,.861);
            vec2 arc = .529*vec2(cos(a),sin(a));
            return length(vec3(radial-arc,p.z)) - (.388+.068*clamp(p.y,-.470,.470));
        #elif defined(OPEN_STEM)
            vec3 q = p-vec3(.090,.437,0.);
            q.xy = turn(.363)*q.xy;
            float pod = length(q*vec3(.909,1.,1.))-.392;
            float stem = rod(p,vec3(-.168,.253,0.),vec3(.077,-.704,0.),.122);
            return smin(pod,stem,.062);
        #elif defined(BUD)
            vec3 q = p-vec3(-.063,.058,0.);
            float pod = length(q)-.610;
            float tip = length(p-vec3(.375,-.280,.235))-.401;
            return min(pod,tip);
        #else
            vec3 q = p-vec3(-.139,.294,0.);
            float pod = length(q*vec3(.968,1.,1.))-.482;
            float stem = rod(p,vec3(-.288,.120,0.),vec3(-.082,-.576,0.),.191);
            float tip = length(p-vec3(.319,.030,.197))-.355;
            return min(smin(pod,stem,.070),tip);
        #endif
        }

        vec3 normalAt(vec3 p) {
            vec2 h = vec2(.0015,0.);
            return normalize(vec3(
                shell(p+h.xyy)-shell(p-h.xyy),
                shell(p+h.yxy)-shell(p-h.yxy),
                shell(p+h.yyx)-shell(p-h.yyx)));
        }

        // The span is the width of the corresponding artwork in model space.
        // Each single-ear slot gets its own square crop.
        float span() {
        #ifdef BAND
            return 1.96;
        #elif defined(OPEN_STEM)
            return ear == 0. ? 2.26 : 1.88;
        #elif defined(IN_EAR) || defined(BEAN)
            return ear == 0. ? 3.20 : 1.88;
        #elif defined(BUD)
            return ear == 0. ? 3.72 : 1.88;
        #elif defined(HOOK)
            return ear == 0. ? 3.16 : 1.88;
        #else
            return ear == 0. ? 3.36 : 1.88;
        #endif
        }

        const vec3 LIGHT = vec3(-.44,.86,.40);

        // Use the surface normal in camera space so the light stays put during the turn.
        // Irradiance and reflection add in linear light. Convert to the artwork's luminance last.
        float studio(vec3 n, float albedo, float gloss, float fabric, float ambient, float shadow) {
            vec3 key = normalize(LIGHT);
            vec3 fill = normalize(vec3(.81,.43,-.25));
            float sky = .5+.5*n.y;
            float nl = max(0.,(dot(n,key)+.36)/1.36);
            float bounce = .12 + .22*sky + .082*max(n.z,0.);
            float diffuse = bounce + .57*nl*shadow + .14*max(dot(n,fill),0.);
            // A diffuse fabric layer lifts the grazing contour, but never inside the ear well.
            float grazing = 1.-clamp(n.z,0.,1.);
            float nap = .052*fabric*sqrt(max(sky,0.))*grazing*shadow;
            vec3 halfVector = normalize(key+vec3(0.,0.,1.));
            float softbox = .091*pow(max(0.,dot(n,halfVector)),8.);
            float side = .062*pow(max(0.,dot(n,normalize(vec3(.87,.41,.30)))),5.);
            float reflected = gloss*(softbox*shadow+side);
            float radiance = (albedo*albedo*diffuse + reflected + nap)*ambient;
            return sqrt(max(radiance,0.));
        }

        float grille(vec2 uv) {
        #ifdef TRANSPARENT
            return mix(.118,.305,smoothstep(.28,.42,length(fract(uv*43.)-.5)));
        #else
            return .20;
        #endif
        }

        #ifdef TRANSPARENT
        float lastTurn() { return smoothstep(.0,.060,abs(pose.x-rest.x)); }

        // Project the material at a 3D surface point into the artwork's calibrated view.
        // Transfer its detail as that surface turns into view, without changing its silhouette.
        vec2 masterUV(vec3 p, float side) {
        #ifdef OVER_EAR
            p.xz = p.xz * turn(rest.x);
            p.yz = p.yz * turn(rest.z);
            p.xy = p.xy * turn(rest.y);
            p.xy = p.xy / (1. - PERSPECTIVE*p.z) - BAND_OFFSET;
            p.x *= side;
        #elif defined(NECKBAND)
            p.x += .014;
        #else
            p.x = side * (p.x - span()*.25);
        #endif
            return .5 + vec2(p.x,-p.y) / span();
        }
        #endif

        vec4 trace(vec2 uv) {
        #ifdef BAND
            #ifdef OVER_EAR
                float side = -1.;
            #else
                float side = 1.;
            #endif
            vec2 center = vec2(side*uv.x,uv.y);
        #ifdef OVER_EAR
            center += BAND_OFFSET;
        #else
            center.x -= .014;
        #endif
        #else
            float side = ear == 0. ? (uv.x > 0. ? -1. : 1.) : -ear;
            vec2 center = vec2(ear == 0. ? span()*.25 - abs(uv.x) : side*uv.x, uv.y);
        #endif
            vec3 ro = vec3(center,1.18);
            vec3 rd = vec3(0.,0.,-1.);
        #ifdef OVER_EAR
            // A long lens gives the nearer earcup a little more weight.
            rd.xy = PERSPECTIVE*center;
            ro.xy -= ro.z * rd.xy;
            rd = normalize(rd);
        #endif
            mat2 roll = turn(pose.y), yaw = turn(pose.x), pitch = turn(pose.z);
            ro.xy = roll * ro.xy;
            ro.yz = pitch * ro.yz;
            rd.yz = pitch * rd.yz;
            ro.xz = yaw * ro.xz;
            rd.xz = yaw * rd.xz;
            float t = .19;
            vec3 p;
            float d = 1.;
        #ifdef OVER_EAR
            // Grazing rays can skim the front pad before reaching the second cup.
            const int steps = 96;
            const float epsilon = .0011;
        #else
            const int steps = 52;
            const float epsilon = .0008;
        #endif
            for (int i=0; i<steps; ++i) {
                p = ro + t*rd;
                d = shell(p);
                if (d <= epsilon || t > 2.22) break;
                t += d;
            }
            if (d > epsilon) return vec4(0.);
            vec3 n = normalAt(p);
            float albedo = .968;
            float gloss = .76;
            float fabric = 0.;
            float ambient = clamp(.43 + 3.6 * shell(p + n*.16),.40,1.);
            float shadow = 1.;
        #ifdef OVER_EAR
            vec3 cup = cupSpace(p);
            float radial = length(cup.yz*vec2(.864,1.));
            float seam = abs(cup.x+.032);
            float arc = length(headband(p));
            float joint = yoke(p,arc);
            if (radial < .378 && p.y < .070 && (p.y < -.240 || joint > .003)) {
                if (cup.x < -.029 || (radial < .165 && cup.x < .04)) {
                    // Foam roll, stitched welt and the recessed driver cloth.
                    float cavity = smoothstep(.15,.202,radial);
                    float rolloff = smoothstep(-.163,-.038,cup.x);
                    float lip = smoothstep(.157,.176,radial)*(1.-smoothstep(.179,.244,radial));
                    float welt = smoothstep(-.197,-.148,cup.x)*(1.-smoothstep(-.145,-.101,cup.x));
                    albedo = mix(.253,.434 + .048*lip + .081*welt - .116*rolloff,cavity);
                    albedo *= .38+.62*smoothstep(.001,.011,seam);
                    ambient *= mix(.76,1.,smoothstep(.145,.195,radial));
                    fabric = .26 + .74*cavity;
                    gloss = .025*cavity;
                } else {
                    // Separate the brushed housing, the bevel and the retaining ring.
                    float lid = smoothstep(.173,.193,cup.x);
                    albedo = mix(.956,.906,lid);
                    albedo *= .86 + .14*smoothstep(-.24,.32,cup.y);
                    albedo *= 1. - .015*smoothstep(.18,.32,radial)*lid;
                    albedo *= .30+.70*smoothstep(.001,.006,abs(cup.x-.082));
                    albedo *= .40+.60*smoothstep(.001,.012,seam);
                    albedo *= 1. - .084*smoothstep(.103,.178,cup.x)*(1.-lid);
                    gloss = mix(.39,.257,lid);
                    if (p.y > -.240) albedo *= .50+.50*smoothstep(.003,.019,joint);
                }
            } else {
                if (p.y > .511 && arc < .714) {
                    albedo = .417;
                    fabric = 1.;
                    gloss = .022;
                } else {
                    albedo = .924*(.72+.28*smoothstep(.632,.710,arc));
                    gloss = .35;
                }
                float join = min(abs(p.y-.148),abs(p.z+.116));
                if (p.y > .511) join = min(join,abs(arc-.714));
                if (arc < .715) join = min(join,abs(p.y-.512));
                albedo *= .29+.71*smoothstep(.0,.005,join);
            }
            // Sample the visibility of the overhead softbox behind the band and ear pads.
            vec3 lamp = normalize(LIGHT) * vec3(side,1.,1.);
            lamp.xy = roll * lamp.xy;
            lamp.yz = pitch * lamp.yz;
            lamp.xz = yaw * lamp.xz;
            vec3 origin = p + n*.026;
            float nearField = shell(origin + lamp*.117) / .117;
            float farField = shell(origin + lamp*.31) / .31;
            shadow = .17 + .83*smoothstep(-.30,.53,min(nearField,farField));
            ambient *= .74 + .26*smoothstep(.0,.050,shell(p + n*.055));
        #elif defined(NECKBAND)
            vec3 end = vec3(abs(p.x),p.y,p.z)-vec3(.175,.608,.055);
            if (length(end)<.107) {
                albedo = dot(end,vec3(-.74,-.30,.60))>.093 ? .18 : .61;
                gloss = .18;
            } else if (p.x<-.55 && abs(p.y+.046)<.09 && p.z>.04) {
                float button = length(vec2(p.x+.616,max(abs(p.y+.046)-.046,0.)));
                albedo = .92-.34*(1.-smoothstep(.0,.004,abs(button-.022)));
            } else {
                albedo = .92;
            }
        #elif defined(CLIP)
            if (p.x > 0. && p.y < -.125) {
                vec3 b = p-vec3(.454,-.339,0.);
                vec3 v = normalize(vec3(-.68,.04,.73));
                vec2 plane = vec2(dot(b,vec3(v.z,0.,-v.x)), b.y);
                if (dot(b,v) > 0. && length(plane*vec2(1.13,.91)) < .142) {
                    albedo = grille(plane);
                    gloss = .12;
                }
            }
            if (p.x < 0. && p.y < .10) {
                albedo *= .57+.43*smoothstep(.002,.010,abs(p.x+.378));
            }
        #elif defined(RING)
            float ring = length(p.xy-vec2(.351,-.277));
            if (ring>.164 && ring<.313 && p.z>.14) {
                albedo=grille(p.xy);
                gloss=.17;
            }
        #elif defined(BEAN)
            vec2 vent = turn(-.74)*(p.xy-vec2(.305,-.573));
            if (length(vent*vec2(.88,1.34))<.122 && p.z>.0) {
                albedo=grille(vent);
                gloss=.12;
            }
        #elif defined(HOOK)
            vec2 v = turn(.36)*(p.xy-vec2(.513,-.139));
            if (length(vec2(v.x,max(0.,abs(v.y)-.102))) < .078 && p.z>.0) {
                albedo=grille(v);
                gloss=.10;
            }
        #elif defined(OPEN_STEM)
            vec2 v = turn(.34)*(p.xy-vec2(.391,.333));
            if (length(vec2(v.x,max(0.,abs(v.y)-.104))) < .066 && p.z>.0) {
                albedo=grille(v);
                gloss=.10;
            }
        #else
            #ifdef BUD
                vec3 tip = p-vec3(.375,-.280,.235);
                float radius = .401;
                vec2 vent = turn(-.48)*(p.xy-vec2(-.405,.012));
            #else
                vec3 tip = p-vec3(.319,.030,.197);
                float radius = .355;
                vec2 vent = turn(-.32)*(p.xy-vec2(.028,-.514));
            #endif
            if (length(tip)<radius+.001) {
                float port = dot(tip/radius, normalize(vec3(.735,-.347,.590)));
                albedo = mix(.62,.104,smoothstep(.89,.928,port));
                gloss = .13;
            } else {
                albedo *= .71+.29*smoothstep(.002,.009,abs(p.z-.12));
                if (length(vec2(vent.x,max(0.,abs(vent.y)-.038)))<.024 && p.z>0.) {
                    albedo=.11;
                    gloss=.10;
                }
            }
        #endif
            n.xz = n.xz * yaw;
            n.yz = n.yz * pitch;
            n.xy = n.xy * roll;
            n.x *= side;
            float tone = studio(n,albedo,gloss,fabric,ambient,shadow);
        #ifdef TRANSPARENT
            // Fine texture anchored to the material rather than screen or time.
            vec3 cell = fract(floor(330. * p)*vec3(.1031,.1030,.0973));
            cell += dot(cell,cell.yxz+33.33);
            float grain = fract((cell.x + cell.y)*cell.z)-.5;
            tone += grain*(.026 + .036*fabric);
        #endif
            float index = (clamp(tone,0.,.978)*255.+.5)/256.;
            vec3 color = textureLod(palette,vec2(index,.5),0.).rgb;
        #ifdef TRANSPARENT
            float angle = abs(pose.x - rest.x);
            if (angle < .30) {
                vec2 artworkUV = mix(gl_FragCoord.xy/edge,masterUV(p,side),lastTurn());
                vec4 material = textureLod(artwork,artworkUV,0.);
                float facing = smoothstep(.06,.42,n.z);
                float blend = (1.-smoothstep(.0,.30,angle))*facing;
                color += blend * (material.rgb - material.a * color);
            }
        #endif
            return vec4(color,1.);
        }

        void main() {
        #ifdef TRANSPARENT
            float remaining = lastTurn();
            vec2 at = gl_FragCoord.xy/edge;
            if (remaining == 0.) {
                pixel = textureLod(artwork,at,0.);
                return;
            }
        #endif
            float width = span() / zoom;
            vec2 uv = (gl_FragCoord.xy / edge - .5) * width;
        #ifdef TRANSPARENT
            // GLES reads bottom-up. Android's premultiplied RGBA bitmap starts at the top.
            uv.y = -uv.y;
        #endif
            vec4 c = vec4(0.);
            if (abs(uv.y) < 1.05) {
                for (int i=0;i<4;i++) {
                    vec2 sampleOffset = (vec2(i&1,i>>1)-.5)*.5*width/edge;
                    c += trace(uv+sampleOffset);
                }
            }
            pixel = c * .25;
        #ifdef TRANSPARENT
            // Resolve coverage against the exact master at rest, including vents and fine seams.
            if (remaining < 1.) {
                vec4 master = textureLod(artwork,at,0.);
                vec4 resolved = mix(master,pixel,remaining);
                if (master.a != pixel.a && resolved.a > 0.) {
                    // Converge to a single edge. The shrinking footprint bounds how far the
                    // surface may extend past the artwork, or stop short of its outline.
                    vec2 dx = vec2(remaining*.024,0.);
                    vec4 a = vec4(textureLod(artwork,at+dx,0.).a, textureLod(artwork,at-dx,0.).a,
                                  textureLod(artwork,at+dx.yx,0.).a, textureLod(artwork,at-dx.yx,0.).a);
                    vec2 lo = min(a.xy,a.zw), hi = max(a.xy,a.zw);
                    float coverage = clamp(pixel.a, min(master.a,min(lo.x,lo.y)), max(master.a,max(hi.x,hi.y)));
                    resolved *= mix(coverage,pixel.a,smoothstep(.7,1.,remaining)) / resolved.a;
                }
                pixel = resolved;
            }
        #else
            pixel.a = 1.;
        #endif
        }
    """
}
