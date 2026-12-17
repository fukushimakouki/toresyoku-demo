/* Gym equipment belongs to the journal. Measure its live position in viewport pixels.
   Each pose uses the same foot origin and hand coordinates as the walking character. */
window.BuddyExercises = (() => {
    'use strict';
    const clamp = (n, lo, hi) => Math.max(lo, Math.min(n, hi));
    const mix = (a, b, t) => a + (b - a) * t;
    const ease = t => t * t * (3 - 2 * t);
    const sides = [-1, 1];
    const lowHands = [[-10, -18], [10, -18]];
    const carryHands = [[-21, -44], [21, -44]];
    const barHands = [[-15, -62], [15, -62]];
    const ladderHang = 78;
    const ladderSize = 1.43;
    const flipSeconds = 1.24;
    const releaseLift = 3.5;
    const releaseWindow = 0.25;
    const ladderHands = sides.map(side => [-side * 1.25, -ladderHang + side * 2.8]);
    const readyHands = [[-23, -16], [23, -16]];
    const tuckedHands = [[-17, -31], [17, -31]];
    const finishHands = [[-34, -55], [34, -55]];
    const targets = {'monkey-bars':'buddy-ladder', pullup:'.buddy-grip-bar', curls:'.buddy-snack-word'};

    customElements.define('buddy-ladder', class extends HTMLElement {
        connectedCallback() {
            const fitRungs = () => {
                if (!this.clientWidth) return;
                const count = Math.max(3, Math.round((this.clientWidth - 15) / 25) + 1);
                if (count !== this.childElementCount) {
                    this.replaceChildren(...Array.from({length:count}, () => document.createElement('i')));
                }
            };
            fitRungs();
            this.observer = new ResizeObserver(fitRungs);
            this.observer.observe(this);
        }
        disconnectedCallback() { this.observer.disconnect(); }
    });

    function blendHands(from, to, t) {
        return from.map(([x, y], i) => [mix(x, to[i][0], t), mix(y, to[i][1], t)]);
    }
    function curlHands(lift) {
        const angle = mix(0.3, 2.75, lift);
        return sides.map(side => [side * (11 + 13 * Math.sin(angle)), -24 + 13 * Math.cos(angle)]);
    }

    function prepareLadder(track) {
        const rungs = Array.from(track.children);
        if (rungs.length < 3) return null;
        const bounds = track.getBoundingClientRect();
        const offsets = rungs.map(rung => {
            const box = rung.getBoundingClientRect();
            return (box.left + box.width / 2 - bounds.left) / bounds.width - 0.5;
        });
        const last = rungs.length - 1;
        const duration = Math.max(2.5, last * 0.36);
        const releaseBeatsPerSecond = 1.2 * last / duration;
        const rungX = (g, i) => g.x + g.width * offsets[i];
        let held = [], furthest = -1;
        return {
            duration,
            upwardSpeed:2 * releaseLift / releaseWindow * releaseBeatsPerSecond,
            get connected() { return rungs[0].isConnected; },
            startX:g => rungX(g, 0),
            landingX(g) {
                const releaseX = (rungX(g, last - 1) + rungX(g, last)) / 2;
                const releaseSpeed = (rungX(g, last) - rungX(g, last - 2)) / 2 * releaseBeatsPerSecond;
                // Match the speed at the end of the last reach to the slope
                // at the start of the airborne cubic, then slow into landing.
                return releaseX + releaseSpeed * flipSeconds / 3;
            },
            mark(indices = []) {
                for (const i of held) if (!indices.includes(i)) rungs[i].removeAttribute('data-held');
                for (const i of indices) {
                    if (!held.includes(i)) rungs[i].setAttribute('data-held', '');
                    if (i <= furthest) continue;
                    furthest = i;
                    const progress = i === last ? 100 : (offsets[i] + 0.5) * 100;
                    track.style.setProperty('--buddy-traversed', progress + '%');
                }
                held = indices;
            },
            reset() {
                this.mark();
                track.style.removeProperty('--buddy-traversed');
            },
            pose(g, progress, still = false) {
                const travel = progress * (0.8 + 0.2 * progress) * last;
                const beat = still ? Math.round(travel) : travel;
                const pivot = Math.min(last - 1, Math.floor(beat));
                const step = beat - pivot;
                const from = Math.max(0, pivot - 1), to = pivot + 1;
                const freeHand = pivot % 2 === 0 ? 1 : 0;
                const supportX = rungX(g, pivot), fromX = rungX(g, from), toX = rungX(g, to);

                // Both hands are anchored at either end of the beat. Only the
                // free hand travels, dipping below the rail before reaching up.
                const reach = clamp((step - 0.12) / 0.63, 0, 1);
                const movingX = mix(fromX, toX, ease(reach));
                const handDrop = 14 * Math.sin(Math.PI * reach) ** 2;

                // Keep moving through the final grip. Its last quarter gives
                // the body a small lift that continues into the dismount.
                const load = Math.sin(Math.PI * step) ** 2;
                let shift = step - 0.12 * load;
                if (pivot === 0) shift *= shift;
                const x = mix((fromX + supportX) / 2, (supportX + toX) / 2, shift);
                const push = pivot === last - 1 ? clamp((step - 1 + releaseWindow) / releaseWindow, 0, 1) : 0;
                const y = g.catchY + 2 * load - releaseLift * push * push;
                const hands = ladderHands.map(([dx,dy], i) => [
                    (i === freeHand ? movingX : supportX) - x + dx,
                    g.catchY - y + dy + (i === freeHand ? handDrop : 0)
                ]);
                const grips = [pivot];
                if (reach === 0 && from !== pivot) grips.push(from);
                if (reach === 1 && to !== pivot) grips.push(to);
                const moving = ease(clamp(beat, 0, 1));
                // The reaching arm takes over in front as it passes the other.
                // Keep the same lead when that hand becomes the support.
                const turn = ease(clamp((reach - 0.18) / 0.52, 0, 1));
                const armLead = (freeHand === 0 ? 1 : -1) * Math.cos(Math.PI * turn);
                return {
                    x, y, hands, grips, facing:1, size:ladderSize, profile:1, armLead,
                    lag:moving * (0.44 + 0.56 * Math.sin(Math.PI * (beat - 0.21)) ** 2),
                    legStep:moving * Math.sin(Math.PI * beat - 0.42), tuck:0.28
                };
            }
        };
    }

    function flip(p, g, ladder) {
        const release = ladder.pose(g, 1);
        const fold = Math.sin(Math.PI * p), opening = ease(clamp((p-0.67)/0.33,0,1));
        const hands = blendHands(release.hands, tuckedHands, ease(clamp(p/0.26,0,1)));
        return {
            x:mix(release.x,g.landX,1-(1-p)**3),
            y:mix(release.y,g.floor,p*p)-ladder.upwardSpeed*flipSeconds*p*(1-p),
            rotation:-2*Math.PI*ease(clamp(p/0.86,0,1)),
            hands:blendHands(hands, readyHands, opening), size:ladderSize, profile:1-ease(clamp(p/0.2,0,1)),
            armLead:release.armLead, lag:release.lag, legStep:release.legStep,
            fold, tuck:0.28*(1-p)+0.65*fold, marks:'flip', progress:p
        };
    }

    function finishLanding(p, g) {
        const bend = Math.sin(Math.PI * clamp(p/0.32,0,1));
        const salute = ease(clamp((p-0.21)/0.21,0,1));
        const settle = ease(clamp((p-0.75)/0.25,0,1));
        return {
            x:g.landX, y:g.floor, squat:1.35*bend, size:mix(ladderSize,1,settle),
            hands:blendHands(blendHands(readyHands,finishHands,salute),lowHands,settle),
            smile:salute>0.5, marks:'landing', progress:clamp(p/0.46,0,1)
        };
    }

    // Keep the accessible, clickable word in its original layout. The moving glyphs
    // inherit its actual typography, including when the selected meal changes color.
    function prepareLetters(word, layerRoot) {
        const layer = document.createElement('div');
        layer.className = 'buddy-free-weights';
        layer.setAttribute('aria-hidden', 'true');
        const bounds = word.getBoundingClientRect();
        const letters = Array.from(word.children, source => {
            const style = getComputedStyle(source);
            const box = source.getBoundingClientRect();
            const copy = document.createElement('span');
            copy.className = 'buddy-loose-letter';
            copy.textContent = source.textContent;
            for (const name of ['fontFamily','fontSize','fontWeight','fontStyle','lineHeight','letterSpacing','color']) {
                copy.style[name] = style[name];
            }
            copy.style.width = box.width + 'px';
            copy.style.height = box.height + 'px';
            const cap = document.createElement('i');
            cap.className = 'buddy-weight-cap';
            copy.append(cap);
            layer.append(copy);
            return {
                copy, width:box.width,
                dx:box.left + box.width / 2 - (bounds.left + bounds.width / 2),
                dy:box.top + box.height / 2 - (bounds.top + bounds.height / 2),
                height:box.height
            };
        });
        return {
            pickup:letters.map(letter => [letter.dx, letter.dy - 62 + 8]),
            follow(pose) {
                if (!layer.isConnected) {
                    layerRoot.append(layer);
                    word.classList.add('borrowed-by-buddy');
                }
                letters.forEach((letter, i) => {
                    const hand = pose.hands[i];
                    const side = sides[i];
                    const scale = 1 + pose.iron * 0.10;
                    const angle = side * (pose.tilt || 0);
                    const radius = side * (letter.width / 2 + 3) * scale * pose.iron;
                    const cx = pose.x + hand[0] + radius * Math.cos(angle);
                    const cy = pose.y + hand[1] + radius * Math.sin(angle) - 8 * (1 - pose.iron);
                    const left = cx - letter.width / 2, top = cy - letter.height / 2;
                    letter.copy.style.transform = 'translate3d('+left+'px,'+top+'px,0) rotate('+angle+'rad) scale('+scale+')';
                    letter.copy.style.setProperty('--iron', pose.iron);
                });
            },
            release() {
                if (!layer.isConnected) return;
                layer.remove();
                word.classList.remove('borrowed-by-buddy');
            }
        };
    }

    function visibleTarget(target, floorY, header, reach) {
        if (!target.isConnected) return null;
        const rect = target.getBoundingClientRect();
        const x = rect.left + rect.width / 2, y = rect.top + rect.height / 2;
        const top = Math.max(0, header?.getBoundingClientRect().bottom || 0);
        if (!rect.width || y < top + 15 || y + reach > floorY || x < 25 || x > innerWidth - 25) return null;
        return {x, y, width:rect.width};
    }

    function begin(kind, root, startX, ground, {manual, still}) {
        const pullup = kind === 'pullup';
        const onLadder = kind === 'monkey-bars';
        const reach = onLadder ? ladderHang + 8 : 62;
        if (!Object.hasOwn(targets, kind)) return null;
        const target = document.querySelector(targets[kind]);
        if (!target) return null;
        const header = document.querySelector('.global-header');
        let point = visibleTarget(target, ground.floor, header, reach);
        if (!point && manual) {
            target.scrollIntoView({block:'center', inline:'nearest', behavior:'instant'});
            point = visibleTarget(target, ground.floor, header, reach);
        }
        if (!point) return null;

        const ladder = onLadder ? prepareLadder(target) : null;
        if (onLadder && !ladder) return null;
        const letters = kind === 'curls' ? prepareLetters(target, root) : null;
        const pickup = ladder ? ladderHands : letters?.pickup || barHands;
        const start = ladder ? ladder.startX(point) : point.x;
        const distance = Math.abs(start - ground.doorX);
        const facing = start >= ground.doorX ? 1 : -1;
        const runup = Math.min(32, distance * 0.12);
        let elapsed = 0;

        function layout(current, ground) {
            const entryX = ladder ? ladder.startX(current) : current.x;
            const landing = ladder ? ladder.landingX(current) : current.x+Math.sign(innerWidth/2-current.x)*(pullup?23:64);
            return {
                ...ground, ...current, entryX, catchY:current.y+(ladder?ladderHang:62),
                takeoffX:clamp(entryX-facing*runup,ground.left+28,ground.right-28),
                landX:clamp(landing,ground.left+32,ground.right-32)
            };
        }
        const initial = layout(point, ground);
        const outsideStart = g => [startX, g.sidewalk];
        const outsideDoor = g => [g.doorX, g.sidewalk];
        const insideDoor = g => [g.doorX, g.floor];
        const equipment = g => [g.takeoffX, g.floor];
        const landingSpot = g => [g.landX, g.floor];

        // Walk at near-constant speed, with a short acceleration and stop at the ends.
        // Each sampled position gives the renderer the actual distance between footfalls.
        function walkSegment(from, to, {outside=false, depth=0} = {}) {
            const [startX, startY] = from(initial), [endX, endY] = to(initial);
            const length = Math.hypot(endX-startX, endY-startY);
            const pace = depth ? 33 : clamp(length / 5.8, 49, 74);
            if (length < 1) return [0, () => null];
            const seconds = length / pace + 0.18;
            const ramp = Math.min(0.25, 0.18 / seconds);
            const stepSpan = depth ? 14 : clamp(pace * 0.4, 20, 29);
            return [seconds, (p,g) => {
                const progress = p < ramp ? p*p / (2*ramp*(1-ramp))
                    : p > 1-ramp ? 1-(1-p)**2 / (2*ramp*(1-ramp))
                    : (p-ramp/2) / (1-ramp);
                const [ax,ay] = from(g), [bx,by] = to(g);
                return {
                    x:mix(ax,bx,progress), y:mix(ay,by,progress),
                    facing:bx<ax ? -1 : 1, depth,
                    outside:depth ? (depth<0 ? progress<0.76 : progress>0.24) : outside,
                    striding:true, stepSpan, strideBlend:clamp(Math.min(p,1-p)*seconds*7,0,1)
                };
            }];
        }
        function crouch(p, g) {
            const bend = ease(p);
            return {
                x:g.takeoffX, y:g.floor,
                hands:ladder ? blendHands(lowHands,readyHands,bend) : lowHands,
                squat:ladder ? 1.3*bend : bend, size:ladder ? mix(1,1.26,bend) : 1
            };
        }
        function leap(p, g) {
            const bend = Math.sin(Math.PI * p);
            const tuck = ladder ? 0.28*p+0.75*bend : pullup ? 0.05*p+0.55*bend : bend;
            return {
                x:mix(g.takeoffX, g.entryX, ease(p)),
                y:mix(g.floor, g.catchY, 1 - (1 - p) ** (ladder ? 2.7 : 2)),
                hands:blendHands(ladder ? readyHands : lowHands, pickup, ease(p)),
                tuck,
                squat:(1 - p) ** 5, size:ladder ? mix(1.26,ladderSize,p) : 1,
                profile:ladder ? ease(clamp((p-0.5)/0.5,0,1)) : 0,
                pullup:pullup ? ease(p) : 0,
                armLead:-1,
                marks:ladder ? 'launch' : '', progress:p
            };
        }
        function pull(g, lift) {
            const rise = lift * 20;
            return {x:g.x, y:g.catchY-rise, hands:barHands.map(([x,y]) => [x,y+rise]),
                pullup:1, tuck:0.05+0.2*lift};
        }
        function holdWord(g, lift, split) {
            const raised = pickup.map(([x,y]) => [x, y - lift * 5]);
            return {x:g.x, y:g.catchY - lift * 14, hands:blendHands(raised, carryHands, split),
                iron:split, tilt:0.12 * split, tuck:0.35};
        }
        function carry(g, progress) {
            const p = ease(progress);
            return {x:mix(g.x, g.landX, p), y:mix(g.catchY - 14, g.floor, progress ** 2),
                hands:blendHands(carryHands, curlHands(0), p), iron:1, tilt:0.12*(1-p),
                tuck:(1-progress)*0.35+0.55*Math.sin(Math.PI*progress)};
        }
        function curl(g, lift) {
            return {x:g.landX, y:g.floor, hands:curlHands(lift), elbows:[[-11,-24],[11,-24]],
                iron:1, tilt:-lift*0.20, squat:lift*0.12};
        }
        function drop(p, g) {
            return {x:mix(g.x, g.landX, ease(p)), y:mix(g.catchY, g.floor, p*p),
                hands:blendHands(pickup, lowHands, ease(p)), pullup:pullup ? 1-ease(p) : 0,
                tuck:(pullup ? 0.05 : 0.35)*(1-p)+0.45*Math.sin(Math.PI*p)};
        }
        function land(p, g) {
            return {x:g.landX, y:g.floor, hands:lowHands, squat:Math.sin(Math.PI*p)*0.85};
        }

        const set = ladder ? [
            [0.29, (p,g) => ({...ladder.pose(g,0), marks:'catch', progress:p})],
            [ladder.duration, (p,g) => ladder.pose(g,p)],
            [flipSeconds, (p,g) => flip(p,g,ladder)],
            [1.36, finishLanding]
        ] : pullup ? [
            [0.28, (p,g) => pull(g,0)],
            [4.05, (p,g) => pull(g,Math.sin(Math.PI * 3 * p) ** 2)],
            [0.18, (p,g) => pull(g,0)]
        ] : [
            [0.55, (p,g) => holdWord(g,ease(p),0)],
            [0.24, (p,g) => holdWord(g,1,0)],
            [0.56, (p,g) => holdWord(g,1,ease(p))],
            [0.68, (p,g) => carry(g,p)],
            [3.75, (p,g) => curl(g,Math.sin(Math.PI * 3 * p) ** 2)],
            [0.76, (p,g) => carry(g,1-p)],
            [0.55, (p,g) => holdWord(g,1,1-ease(p))],
            [0.50, (p,g) => holdWord(g,1-ease(p),0)]
        ];
        const stages = [
            walkSegment(outsideStart,outsideDoor,{outside:true}),
            walkSegment(outsideDoor,insideDoor,{depth:-1}),
            walkSegment(insideDoor,equipment),
            [ladder?0.30:0.22,crouch],[ladder?0.67:0.80,leap],...set
        ];
        if (!ladder) stages.push([0.64,drop],[0.26,land]);
        stages.push(
            walkSegment(landingSpot,insideDoor),
            walkSegment(insideDoor,outsideDoor,{depth:1})
        );
        return {
            kind, target,
            frame(delta, ground) {
                const current = visibleTarget(target, ground.floor, header, reach);
                if (!current || (ladder && !ladder.connected)) return null;
                elapsed += delta;
                const g = layout(current,ground);
                let pose = null;
                if (still) {
                    // A deliberate tap with reduced motion shows one held pose.
                    if (elapsed < 1.6) pose = ladder ? ladder.pose(g,0.5,true) : pullup ? pull(g,1) : curl(g,1);
                } else {
                    let t = elapsed;
                    for (const [seconds, sample] of stages) {
                        if (t < seconds) { pose = sample(t/seconds,g); break; }
                        t -= seconds;
                    }
                }
                if (letters && pose?.iron != null) letters.follow(pose);
                else letters?.release();
                ladder?.mark(pose?.grips);
                return pose;
            },
            end() { letters?.release(); ladder?.reset(); }
        };
    }
    return {begin};
})();

