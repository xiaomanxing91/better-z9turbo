package com.iqoo.iostheme;

/** Run with javac alongside PageMotion.java, without an Android runtime. */
public final class PageMotionCheck {
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    private static void near(float actual, float expected, String label) {
        check(Math.abs(actual - expected) < .0001f, label + ": " + actual + " vs " + expected);
    }

    private static int checkPageSweeps() {
        int samples = 0;
        for (int scale=1; scale<=4; scale++) {
            int current = 0;
            for (int next : new int[]{1,2,1,0,2,0,1,1,2,1,0}) {
                current = PageMotion.target((17+48*next)*scale,34*scale,48*scale,current,3*scale);
                check(current == next,"wrong page during a held sweep");
                samples++;
            }
        }
        return samples;
    }

    private static int checkPageReversalAndCancel() {
        int samples = 0;
        for (int scale=1; scale<=4; scale++) {
            int size = 34 * scale, step = 48 * scale, hysteresis = 3 * scale;
            int current = 0;
            current = PageMotion.target((17f + 48f * .58f) * scale,
                    size, step, current, hysteresis);
            check(current == 1, "forward crossing did not switch page");
            current = PageMotion.target((17f + 48f * .55f) * scale,
                    size, step, current, hysteresis);
            check(current == 1, "small reversal crossed hysteresis early");
            current = PageMotion.target((17f + 48f * .43f) * scale,
                    size, step, current, hysteresis);
            check(current == 0, "boundary retreat did not restore prior page");

            int cancelledHover = PageMotion.target((17f + 48f * 2) * scale,
                    size, step, -1, hysteresis);
            check(cancelledHover == 2, "cancel setup missed last page");
            int freshGesture = PageMotion.target((17f + 48f * 1.45f) * scale,
                    size, step, -1, hysteresis);
            int staleGesture = PageMotion.target((17f + 48f * 1.45f) * scale,
                    size, step, cancelledHover, hysteresis);
            check(freshGesture == 1 && staleGesture == 2,
                    "new gesture inherited canceled page hysteresis");
            samples += 6;
        }
        return samples;
    }

    private static void checkInterruptedPull() {
        var pull = new PageMotion.PullGesture();
        pull.interrupt();
        check(!pull.drain(false), "reset swallowed a stream the native panel still owns");

        pull.takeOver();
        check(pull.active() && !pull.drain(false), "live pull did not get its next move");
        pull.interrupt(); // Close or change page after already canceling native dispatch.
        pull.interrupt(); // A second reset during close/reopen must preserve ownership.
        check(!pull.active() && pull.drain(false) && pull.drain(false),
                "interrupted pull leaked a move to the canceled native stream");
        check(pull.drain(true) && !pull.drain(false),
                "interrupted pull leaked its terminal event or kept draining afterward");

        pull.takeOver();
        pull.interrupt();
        check(!pull.finish() && !pull.drain(false),
                "fresh down did not clear an interrupted stream missing its terminal event");
        pull.takeOver();
        check(pull.finish() && !pull.active() && !pull.drain(false),
                "normal release or cancel left a live pull");
        System.out.println("PASS: interrupted pull drains until a terminal event or a fresh down");
    }

    private static void checkHeaderTrack() {
        for (int hz : new int[]{30,60,90,120,144}) {
            var track = new PageMotion.HeaderTrack();
            int moving = 0, percent = -1, states = -1;
            for (int frame=0; frame<=hz; frame++) {
                long ms = Math.round(frame * 1000f / hz);
                boolean another = track.frame(ms,1,true,false);
                float t = track.position();
                if (frame == 0) near(t,0,"first drawable frame skipped");
                if (ms >= 450) check(!another && t==1,"header did not settle");
                if (PageMotion.shadeHeaderAlpha(t,0)>.25f && PageMotion.arrive(t,.1f)<.95f) moving++;
                if (percent<0 && PageMotion.pop(t,.24f)>.2f) percent=frame;
                if (states<0 && PageMotion.pop(t,.34f)>.2f) states=frame;
            }
            check(moving>=3 && percent>0 && states>percent,"instant native expansion skipped visible motion at "+hz);
            System.out.println(hz+"Hz: "+moving+" visible motion frames, percent/status at "+percent+"/"+states);
        }
        var track = new PageMotion.HeaderTrack();
        track.frame(0, 1,true,false);
        track.frame(600,1,true,false);
        check(track.position() < .15f,"stall consumed entire animation");
        track.frame(630,.6f,true,false);
        float reversed=track.position();
        track.frame(670,.6f,true,false);
        near(track.position(),reversed,"held reversal reopened");
        track.frame(700,.8f,true,false);
        check(track.position()>reversed,"reopening stuck");
        track.frame(730,0,true,true);
        near(track.position(),0,"exit residue");
        track.frame(810,1,false,false);
        near(track.position(),1,"disabled animations");
        track.reset();
        for(int i=0;i<=100;i++) {
            track.frame(10L*i,i*.01f,true,false);
            near(track.position(),i*.01f,"slow pull lost sync");
        }
    }

    public static void main(String[] args) {
        checkHeaderTrack();
        checkInterruptedPull();
        near(PageMotion.batteryTravel(0),0,"battery origin");
        near(PageMotion.batteryTravel(1),1,"battery destination");
        near(PageMotion.actionScale(1),1,"action did not settle");
        check(PageMotion.actionScale(.65f)>1f, "action spring never overshoots");
        check(PageMotion.homeFade(.1f) > .5f && PageMotion.homeFade(.31f)==0, "home icon handoff");
        for (float limit : new float[]{88, 176, 264, 352}) {
            float held = PageMotion.stretch(limit, 0, limit);
            check(held > .4f * limit && held < .5f * limit, "drag lost or undamped");
            near(PageMotion.stretch(0, held, limit), held, "regrab jumped");
            check(PageMotion.stretch(10*limit, held, limit) <= limit, "stretch exceeded limit");
            near(PageMotion.stretch(-3*limit, held, limit), 0, "drag back past resting position");
            near(held * (1-PageMotion.spring(1)), 0, "residual offset");
        }
        int frames = 0;
        for (int hz : new int[]{60, 90, 120, 144}) {
            float peak = 0f;
            for (int f = 0; f <= hz; f++) {
                float t = (float) f / hz;
                float shade = PageMotion.shadeSpring(t);
                check(shade >= 0 && shade <= 1, "shade overshot endpoint");
                if (f > 0) check(shade > PageMotion.shadeSpring((f - 1f) / hz), "shade reversed or stalled");
                check(PageMotion.shadeHeaderAlpha(.1f, 0) == 0, "icons visible at close handoff");
                float spring = PageMotion.spring(t);
                check(spring >= 0 && spring <= 1.05f, "excess bounce");
                peak = Math.max(peak, spring);
                float released = PageMotion.HELD + (1 - PageMotion.HELD) * spring;
                check(released >= .90f && released < 1.01f, "unstable scale");
                check(PageMotion.headerAlpha(t, 1f) == 0f, "top visible while scrubbing");
                float service = PageMotion.serviceReveal(t, 1);
                float space = PageMotion.serviceSpace(t, 1);
                check(service <= space + .001f, "label appeared before room was available");
                check(PageMotion.serviceSpace(t, 0) == 0 && PageMotion.serviceReveal(t, 0) == 0, "empty service row");
                check(PageMotion.serviceSpace(1, spring) <= 1.05f, "service spring overshot");
                float travel = PageMotion.batteryTravel(t);
                float right = 1190 - 63 * travel, center = 68 + 308 * travel;
                check(right <= 1190 && right >= 1126 && center >= 68 && center <= 379, "battery left flight bounds");
                check(PageMotion.actionScale(t) >= .57f && PageMotion.actionScale(t) <= 1.04f, "excess action scale");
                if (f > 0) {
                    float prior = PageMotion.batteryTravel((f-1f)/hz);
                    check(travel >= prior-.002f && travel-prior < .13f, "battery jumped or reversed");
                }
                frames++;
            }
            check(peak > 1.015f && PageMotion.spring(1) == 1f, "spring does not settle");
        }
        check(PageMotion.headerAlpha(0, 0) == 0 && PageMotion.headerAlpha(1, 0) == 1, "header endpoints");
        near(PageMotion.serviceSpace(1, 1), 1, "open service spacing");
        near(PageMotion.serviceReveal(1, 1), 1, "open service label");
        near(PageMotion.railAlpha(.99f, false, 0f), 1f, "hidden media hid interactive navigation");
        near(PageMotion.railAlpha(1f, true, 0f), 0f, "rail outlived exit");
        near(PageMotion.railAlpha(.995f, false, .1f), 1f, "rail stayed dim after reversing exit");
        near(PageMotion.railAlpha(0f, false, 1f), 0f, "rail visible on closed panel");
        check(PageMotion.headerAlpha(.3f, 0) > .25f, "late header");
        for (int factor : new int[]{1, 2, 3, 4}) {
            for (int i = 0; i < 3; i++) {
                int center = (17 + 48 * i) * factor;
                float previous = -1f;
                for (int offset = -96; offset <= 96; offset++) {
                    float pull = PageMotion.pull(center + offset * factor, 34 * factor, 48 * factor, i);
                    check(pull >= previous && pull <= 1f, "rail pull reversed or overshot");
                    check(Math.signum(pull) == Math.signum(offset), "rail bent away from finger");
                    near(pull, PageMotion.pull(17 + offset, 34, 48, 0), "density-dependent pull");
                    previous = pull;
                }
            }
            int active = 0, changes = 0;
            for (int y : new int[]{17, 40, 42, 40, 45, 65, 88, 90, 88, 94, 113, 135, 89, 85, 65, 38, 37, 17, -5}) {
                int hit = PageMotion.target(y * factor, 34 * factor, 48 * factor, active, 3 * factor);
                if (active != hit) changes++;
                active = hit;
            }
            check(active == 0 && changes == 4, "oscillating page boundary");
            check(PageMotion.target(113 * factor, 34 * factor, 48 * factor, 0, 3 * factor) == 2, "fast drag skipped last page");
        }
        System.out.println("PASS: " + frames + " motion samples, " + checkPageSweeps()
                + " scrub retargets, " + checkPageReversalAndCancel()
                + " reversal/cancel samples; rail sweeps at four densities, jitter and direct first-to-last jump");
    }
}
