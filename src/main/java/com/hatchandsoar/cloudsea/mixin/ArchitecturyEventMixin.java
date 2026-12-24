package com.hatchandsoar.cloudsea.mixin;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Fixes a random crash while the game loads (ConcurrentModificationException
 * in Architectury's EventFactory). Architectury keeps event listeners in a
 * plain ArrayList. Some mods register theirs from a loading thread while the
 * game is already looping over that list. Here all access is locked, and an
 * event loops over its own copy, so a new listener cannot disturb it.
 *
 * Only applied when Architectury is installed, see the requiredMods entry in
 * neoforge.mods.toml.
 */
@Pseudo
@Mixin(targets = "dev.architectury.event.EventFactory$EventImpl", remap = false)
abstract class ArchitecturyEventMixin<T> {
    @Shadow
    @Final
    private Function<List<T>, T> function;
    @Shadow
    private T invoker;
    @Shadow
    private ArrayList<T> listeners;

    /** @author Lassandriel
     *  @reason a listener registered in between must not make this return null */
    @Overwrite
    public T invoker() {
        synchronized (this) {
            if (invoker == null) {
                update();
            }
            return invoker;
        }
    }

    /** @author Lassandriel
     *  @reason locked */
    @Overwrite
    public void register(T listener) {
        synchronized (this) {
            listeners.add(listener);
            invoker = null;
        }
    }

    /** @author Lassandriel
     *  @reason locked */
    @Overwrite
    public void unregister(T listener) {
        synchronized (this) {
            listeners.remove(listener);
            invoker = null;
        }
    }

    /** @author Lassandriel
     *  @reason locked */
    @Overwrite
    public boolean isRegistered(T listener) {
        synchronized (this) {
            return listeners.contains(listener);
        }
    }

    /** @author Lassandriel
     *  @reason locked */
    @Overwrite
    public void clearListeners() {
        synchronized (this) {
            listeners.clear();
            invoker = null;
        }
    }

    /** @author Lassandriel
     *  @reason the event gets its own copy of the list */
    @Overwrite
    public void update() {
        synchronized (this) {
            invoker = listeners.size() == 1 ? listeners.get(0) : function.apply(new ArrayList<>(listeners));
        }
    }
}
