package com.xsxs18.xoptizer.sync;

import com.xsxs18.xoptizer.Opt;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Sounds and level events we already played on our side. When the server sends the same one shortly after, it is the
 * late copy of what we predicted and gets dropped, so nothing plays twice.
 */
public final class Echoes {
    private record Sound(Identifier id, double x, double y, double z, double radiusSq, long until) {
    }

    private record Event(int type, BlockPos pos, double radiusSq, long until) {
    }

    private static final List<Sound> SOUNDS = new ArrayList<>();
    private static final List<Event> EVENTS = new ArrayList<>();
    private static final List<Event> EXPLOSIONS = new ArrayList<>();

    /** How many server copies were left out; the in-game test reads these. */
    public static int droppedSounds;
    public static int droppedEvents;
    public static int droppedExplosions;

    private Echoes() {
    }

    public static void expectSound(SoundEvent sound, Vec3 at, double radius) {
        SOUNDS.add(new Sound(sound.location(), at.x, at.y, at.z, radius * radius, Opt.now() + Opt.answerWindowMs()));
    }

    public static void expectEvent(int type, BlockPos pos, double radius) {
        EVENTS.add(new Event(type, pos.immutable(), radius * radius, Opt.now() + Opt.answerWindowMs()));
    }

    public static void expectExplosion(Vec3 center) {
        EXPLOSIONS.add(new Event(0, BlockPos.containing(center), 1.0, Opt.now() + Opt.answerWindowMs()));
    }

    /** True if the server's explosion is one we already showed, which is then used up. */
    public static boolean takeExplosion(Vec3 center) {
        if (EXPLOSIONS.isEmpty()) {
            return false;
        }
        long now = Opt.now();
        BlockPos at = BlockPos.containing(center);
        for (Iterator<Event> it = EXPLOSIONS.iterator(); it.hasNext(); ) {
            Event e = it.next();
            if (e.until < now) {
                it.remove();
            } else if (e.pos.distSqr(at) <= e.radiusSq) {
                it.remove();
                droppedExplosions++;
                return true;
            }
        }
        return false;
    }

    /** True if the server sound is the echo of one we played, which is then used up. */
    public static boolean takeSound(SoundEvent sound, double x, double y, double z) {
        if (SOUNDS.isEmpty()) {
            return false;
        }
        long now = Opt.now();
        Identifier id = sound.location();
        for (Iterator<Sound> it = SOUNDS.iterator(); it.hasNext(); ) {
            Sound s = it.next();
            if (s.until < now) {
                it.remove();
            } else if (s.id.equals(id) && distSq(s.x - x, s.y - y, s.z - z) <= s.radiusSq) {
                it.remove();
                droppedSounds++;
                return true;
            }
        }
        return false;
    }

    public static boolean takeEvent(int type, BlockPos pos) {
        if (EVENTS.isEmpty()) {
            return false;
        }
        long now = Opt.now();
        for (Iterator<Event> it = EVENTS.iterator(); it.hasNext(); ) {
            Event e = it.next();
            if (e.until < now) {
                it.remove();
            } else if (e.type == type && e.pos.distSqr(pos) <= e.radiusSq) {
                it.remove();
                droppedEvents++;
                return true;
            }
        }
        return false;
    }

    private static double distSq(double dx, double dy, double dz) {
        return dx * dx + dy * dy + dz * dz;
    }

    public static void clear() {
        SOUNDS.clear();
        EVENTS.clear();
        EXPLOSIONS.clear();
    }
}
