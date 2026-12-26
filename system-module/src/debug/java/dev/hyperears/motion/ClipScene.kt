package dev.hyperears.motion

/** Procedural solids in object space. The second earpiece mirrors the geometry, not the lighting. */
internal object ClipScene {
    val vertex = """#version 300 es
        void main() {
            vec2 v = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
            gl_Position = vec4(v * 2.0 - 1.0, 0.0, 1.0);
        }
    """

    val fragment = """#version 300 es
        precision highp float;
        uniform vec3 finish;
        uniform vec3 pose; // yaw, roll, pitch
        uniform float edge;
        uniform float ear; // -1 left, 1 right, 0 combined
        out vec4 pixel;

        mat2 turn(float a) { return mat2(cos(a), sin(a), -sin(a), cos(a)); }

        float smin(float a, float b, float k) {
            float h = max(k - abs(a-b), 0.0);
            return min(a, b) - h*h/(4.0*k);
        }

        // Flexible bridge with a straight section and a thicker sleeve at either end.
        float shell(vec3 p) {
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
        }

        vec3 normalAt(vec3 p) {
            vec2 h = vec2(.0015,0.);
            return normalize(vec3(
                shell(p+h.xyy)-shell(p-h.xyy),
                shell(p+h.yxy)-shell(p-h.yxy),
                shell(p+h.yyx)-shell(p-h.yyx)));
        }

        vec3 trace(vec2 uv) {
            float side = ear == 0. ? (uv.x > 0. ? -1. : 1.) : ear;
            vec2 center = vec2(ear == 0. ? .785 - abs(uv.x) : side*uv.x, uv.y);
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
            if (d > .001) return vec3(0.);
            vec3 n = normalAt(p);
            vec3 body = .085 + .915 * finish;
            float rough = 1.;
            float occlusion = clamp(.58 + 2.1*shell(p + n*.20),.65,1.);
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
            spec += .24*exp(-48.*pow(abs(r.y-.53+.27*r.x),2.))*smoothstep(-.40,.33,r.z);
            spec += .23*max(0.,-r.y)*max(0.,-r.z);
            return color+vec3(.97,.98,1.)*rough*spec*(1.-color*.46);
        }

        void main() {
            float span = ear == 0. ? 3.36 : 1.88;
            vec2 uv = (gl_FragCoord.xy / edge - .5) * span;
            if (abs(uv.y)>1.05) { pixel=vec4(0.,0.,0.,1.); return; }
            vec3 c = vec3(0.);
            for (int i=0;i<4;i++) {
                vec2 sampleOffset = (vec2(i&1,i>>1)-.5)*.5*span/edge;
                c += trace(uv+sampleOffset);
            }
            pixel = vec4(c*.25,1.);
        }
    """
}
