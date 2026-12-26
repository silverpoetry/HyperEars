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
        uniform vec3 finish;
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
            p -= vec3(.482,-.382,0.);
            p.xy = turn(.29)*p.xy;
            return p;
        }
        #endif

        float shell(vec3 p) {
        #ifdef OVER_EAR
            vec3 q = cupSpace(p);
            float radial = length(q.yz*vec2(.82,1.));
            float cushion = length(vec2(q.x+.111,radial-.264))-.104;
            float disk = length(vec2(max(0.,abs(q.x-.082)-.057), max(0.,radial-.262)))-.104;
            float outer = smin(disk,cushion,.015);
            vec2 arc = vec2(p.x,max(0.,p.y-.055));
            float strap = length(vec2(length(arc)-.659, max(0.,abs(p.z)-.053)))-.073;
            float lining = length(vec2(length(arc)-.611,max(0.,abs(p.z)-.040)))-.068;
            strap = min(strap,max(lining,.392-p.y));
            return smin(outer,max(strap,-p.y-.26),.035);
        #elif defined(NECKBAND)
            vec3 q = vec3(abs(p.x),p.y,p.z);
            float cable = max(length(vec2(length(q.xy*vec2(1.,.79))-.609,p.z))-.024,p.y-.535);
            float button = rod(p,vec3(-.607,-.108,0.),vec3(-.607,.084,0.),.055);
            float bud = length((q-vec3(.30,.617,0.))*vec3(.82,1.,1.))-.135;
            float tip = length(q-vec3(.158,.58,.055))-.102;
            return min(min(smin(cable,bud,.032),tip),button);
        #elif defined(CLIP)
            // Flexible bridge with a straight section and a thicker sleeve at either end.
            vec3 q = p - vec3(0., .08, 0.);
            float u = p.y;
            float radius = .072 + .022 * (1.-smoothstep(-.18, .16, u));
            float band = length(vec2(length(vec2(q.x,max(q.y,0.)))-.456,q.z)) - radius;
            band = max(band, -.29-u);
            vec3 back = p - vec3(-.456,-.24,0.);
            back.x -= .10*back.y;
            float pod = length(back*vec3(1.,.616,1.08)) - .244;
            vec3 front = p - vec3(.456,-.316,0.);
            float speaker = length(front) - .255;
            return smin(smin(pod,band,.097),speaker,.052);
        #elif defined(HOOK)
            vec3 q = p-vec3(0.,.068,0.);
            q.xy = turn(.30)*q.xy;
            float arch = length(vec2(length(vec2(q.x,max(q.y,0.)))-.455,p.z))-.070;
            float back = rod(q,vec3(-.454,-.18,0.),vec3(-.326,-.474,0.),.161);
            float vent = rod(q,vec3(.45,-.17,0.),vec3(.43,-.424,0.),.156);
            return smin(max(arch,-q.y-.32),min(back,vent),.135);
        #elif defined(RING)
            float rear = length(p-vec3(-.233,.19,0.))-.412;
            vec3 q = p-vec3(.232,-.235,.102);
            float ring = length(vec2(length(q.xy)-.253,q.z))-.113;
            return smin(rear,ring,.102);
        #elif defined(BEAN)
            // Project onto a circular arc so the rounded end caps meet it tangentially.
            vec2 radial = vec2(.418-p.x,p.y);
            float a = clamp(atan(radial.y,radial.x),-.81,.81);
            vec2 arc = .504*vec2(cos(a),sin(a));
            return length(vec3(radial-arc,p.z)) - (.324+.09*clamp(p.y,-.47,.47));
        #else
            #ifdef BUD
                vec3 q = p-vec3(-.132,.016,0.);
            #else
                vec3 q = p-vec3(-.106,.266,0.);
            #endif
            float pod = length(q*vec3(.89,1.,1.))-.39;
            #ifdef OPEN_STEM
                float stem = rod(p,vec3(-.356,.18,0.),vec3(-.112,-.62,0.),.103);
                float nozzle = length((q-vec3(.244,-.092,.064))*vec3(.78,1.,1.))-.259;
                return smin(smin(pod,nozzle,.132),stem,.101);
            #else
                vec3 tip = q-vec3(.466,-.175,.182);
                float rubber = length(tip)-.258;
                #ifndef BUD
                    float stem = rod(p,vec3(-.273,.156,0.),vec3(-.084,-.49,0.),.146);
                    pod = smin(pod,stem,.118);
                #endif
                return min(pod,rubber);
            #endif
        #endif
        }

        vec3 normalAt(vec3 p) {
            vec2 h = vec2(.0015,0.);
            return normalize(vec3(
                shell(p+h.xyy)-shell(p-h.xyy),
                shell(p+h.yxy)-shell(p-h.yxy),
                shell(p+h.yyx)-shell(p-h.yyx)));
        }

        vec4 trace(vec2 uv) {
        #ifdef BAND
            #ifdef OVER_EAR
                float side = -1.;
            #else
                float side = 1.;
            #endif
            vec2 center = vec2(side*uv.x,uv.y);
        #else
            float side = ear == 0. ? (uv.x > 0. ? -1. : 1.) : -ear;
            vec2 center = vec2(ear == 0. ? .785 - abs(uv.x) : side*uv.x, uv.y);
        #endif
            vec3 ro = vec3(center,1.18);
            vec3 rd = vec3(0.,0.,-1.);
            mat2 roll = turn(pose.y), yaw = turn(pose.x), pitch = turn(pose.z);
            ro.xy = roll * ro.xy;
            ro.yz = pitch * ro.yz;
            rd.yz = pitch * rd.yz;
            ro.xz = yaw * ro.xz;
            rd.xz = yaw * rd.xz;
            float t = .19;
            vec3 p;
            float d = 1.;
            for (int i=0; i<52; ++i) {
                p = ro + t*rd;
                d = shell(p);
                if (d < .0008 || t > 2.22) break;
                t += d;
            }
            if (d > .001) return vec4(0.);
            vec3 n = normalAt(p);
            vec3 body = .085 + .915 * finish;
            float rough = 1.;
            float occlusion = clamp(.58 + 2.1*shell(p + n*.20),.65,1.);
        #ifdef OVER_EAR
            vec3 cup = cupSpace(p);
            if (cup.x < -.014 && p.y < .055) {
                body *= length(cup.yz*vec2(.82,1.)) < .16 ? .115 : .365;
                rough = .44;
            } else if (p.y > .399 && length(p.xy-vec2(0.,.055)) < .613) {
                body *= .44;
                rough = .38;
            } else if (p.y < -.075) {
                body *= .50+.50*smoothstep(.002,.012,abs(cup.x-.103));
            }
        #elif defined(NECKBAND)
            if (abs(p.x)<.195 && p.y>.45) { body*=.47; rough=.46; }
            if (p.x<-.55 && abs(p.y)<.108 && p.z>.04) body*=.78;
        #elif defined(CLIP)
            if (p.x > 0. && p.y < -.125) {
                vec3 b = p-vec3(.456,-.316,0.);
                vec3 v = normalize(vec3(-.68,.04,.73));
                vec2 plane = vec2(dot(b,vec3(v.z,0.,-v.x)), b.y);
                float grill = length(plane*vec2(1.13,.91));
                if (dot(b,v) > 0. && grill < .156) {
                    body *= .63;
                    if (grill < .140) {
                        float hole = length(fract(plane*43.)-.5);
                        body = mix(vec3(.044,.045,.051),vec3(.23,.24,.25),smoothstep(.26,.39,hole));
                        rough = .1;
                    }
                }
            }
            if (p.x < 0. && p.y < .10) {
                float seam = abs(p.x+.456-.10*(p.y+.24));
                body *= .57+.43*smoothstep(.002,.010,seam);
                float vent = length(vec2(p.x+.556,max(abs(p.y+.350)-.026,0.)));
                if (vent < .016 && p.z>0.) { body=vec3(.085); rough=.12; }
            }
            if (p.y>.10) {
                body *= .92;
                rough = .62;
            }
        #elif defined(RING)
            float ring = length(p.xy-vec2(.232,-.235));
            if (ring>.164 && ring<.337 && p.z>.14) { body=vec3(.17); rough=.20; }
        #elif defined(BEAN)
            if (length((p.xy-vec2(.186,-.447))*vec2(1.,1.35))<.122 && p.z>.0) {
                body=vec3(.123);
                rough=.17;
            }
        #elif defined(HOOK)
            vec2 v = turn(.30)*(p.xy-vec2(0.,.068));
            if (length((v-vec2(.444,-.326))*vec2(1.,.42)) < .078 && p.z>0.) {
                body=vec3(.15); rough=.19;
            }
        #elif defined(OPEN_STEM)
            if (length((p.xy-vec2(.349,.179))*vec2(1.4,1.)) < .119 && p.z>.0) {
                body=vec3(.110); rough=.17;
            }
        #else
            #ifdef BUD
                vec3 q = p-vec3(-.132,.016,0.);
            #else
                vec3 q = p-vec3(-.106,.266,0.);
                if (length((p.xy-vec2(-.106,-.430))*vec2(1.,.46))<.024 && p.z>.0) {
                    body=vec3(.078); rough=.1;
                }
            #endif
            vec3 tip = q-vec3(.466,-.175,.182);
            if (length(tip)<.261) {
                body *= dot(tip,vec3(.64,-.25,.726)) > .220 ? .093 : .53;
                rough = .34;
            } else {
                body *= .68+.32*smoothstep(.001,.010,abs(q.z-.12));
            }
        #endif
            n.xz = n.xz * yaw;
            n.yz = n.yz * pitch;
            n.xy = n.xy * roll;
            n.x *= side;
            vec3 r = reflect(vec3(0.,0.,-1.),n);
            float key = max(0.,dot(n,normalize(vec3(-.52,.83,.62))));
            float rim = pow(1.-clamp(n.z,0.,1.),3.);
            vec3 color = body * (.57+.19*n.y+.26*key+.085*r.x*r.x)*occlusion;
            // Softbox, ceiling strip, cool fill and reflected lower rim.
            float a = max(0.,dot(r,normalize(vec3(-.65,.83,.24))));
            float b = max(0.,dot(r,normalize(vec3(.93,.34,-.16))));
            float spec = .52*pow(a,9.)+.36*pow(b,18.)+.30*rim;
            // Keep dark finishes distinct from the island's black backing at icon size.
            spec += .24*(1.-max(finish.r,max(finish.g,finish.b)))*(1.-max(n.z,0.));
            spec += .24*exp(-48.*pow(abs(r.y-.53+.27*r.x),2.))*smoothstep(-.40,.33,r.z);
            spec += .23*max(0.,-r.y)*max(0.,-r.z);
            color += vec3(.97,.98,1.)*rough*spec*(1.-color*.46);
            return vec4(min(color,vec3(1.)),1.);
        }

        void main() {
        #ifdef BAND
            float span = 1.96;
        #else
            float span = ear == 0. ? 3.36 : 1.88;
        #endif
            span /= zoom;
            vec2 uv = (gl_FragCoord.xy / edge - .5) * span;
        #ifdef TRANSPARENT
            // GLES reads bottom-up. Android's premultiplied RGBA bitmap starts at the top.
            uv.y = -uv.y;
        #endif
            vec4 c = vec4(0.);
            if (abs(uv.y) < 1.05) {
                for (int i=0;i<4;i++) {
                    vec2 sampleOffset = (vec2(i&1,i>>1)-.5)*.5*span/edge;
                    c += trace(uv+sampleOffset);
                }
            }
            pixel = c * .25;
        #ifndef TRANSPARENT
            pixel.a = 1.;
        #endif
        }
    """
}
