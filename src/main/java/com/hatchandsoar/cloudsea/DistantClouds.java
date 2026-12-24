package com.hatchandsoar.cloudsea;

import com.mojang.logging.LogUtils;

import it.unimi.dsi.fastutil.longs.LongArrayList;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;

import net.minecraft.world.level.block.state.BlockState;

/**
 * Gives the far clouds drawn by Distant Horizons full sky light. Distant
 * Horizons works out the sky light of far terrain on its own, so without this
 * the shadow of an island looks like a black hole in the clouds.
 *
 * Distant Horizons is optional and not needed to compile this mod, so its
 * classes are looked up by name. If a later version looks different, the far
 * clouds simply keep the light Distant Horizons gave them.
 */
public final class DistantClouds {
    private static final int FULL_LIGHT = 15;
    private static final String CORE = "com.seibel.distanthorizons.core.";

    private static final MethodHandle COLUMNS;
    private static final MethodHandle MAPPING;
    private static final MethodHandle MAPPING_SIZE;
    private static final MethodHandle WRAPPER;
    private static final MethodHandle UNWRAP;
    private static final MethodHandle ID;
    private static final MethodHandle SET_SKY_LIGHT;

    private static volatile boolean working;

    static {
        MethodHandle columns = null;
        MethodHandle mapping = null;
        MethodHandle size = null;
        MethodHandle wrapper = null;
        MethodHandle unwrap = null;
        MethodHandle id = null;
        MethodHandle setSkyLight = null;
        try {
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            Class<?> source = Class.forName(CORE + "dataObjects.fullData.sources.FullDataSourceV2");
            Class<?> idMap = Class.forName(CORE + "dataObjects.fullData.FullDataPointIdMap");
            Class<?> point = Class.forName(CORE + "util.FullDataPointUtil");
            Class<?> state = Class.forName(CORE + "wrapperInterfaces.block.IBlockStateWrapper");
            columns = generic(lookup.unreflectGetter(source.getField("dataPoints")), LongArrayList[].class);
            mapping = generic(lookup.unreflectGetter(source.getField("mapping")), Object.class);
            size = generic(lookup.unreflect(idMap.getMethod("size")), int.class);
            wrapper = lookup.unreflect(idMap.getMethod("getBlockStateWrapper", int.class));
            wrapper = wrapper.asType(wrapper.type().generic().changeParameterType(1, int.class));
            unwrap = generic(lookup.unreflect(state.getMethod("getWrappedMcObject")), Object.class);
            id = lookup.unreflect(point.getMethod("getId", long.class));
            setSkyLight = lookup.unreflect(point.getMethod("setSkyLight", long.class, int.class));
            working = true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            giveUp(e);
        }
        COLUMNS = columns;
        MAPPING = mapping;
        MAPPING_SIZE = size;
        WRAPPER = wrapper;
        UNWRAP = unwrap;
        ID = id;
        SET_SKY_LIGHT = setSkyLight;
    }

    private DistantClouds() {
    }

    /** Called after Distant Horizons worked out the sky light of a section. */
    public static void light(Object section) {
        if (!working) {
            return;
        }
        try {
            boolean[] clouds = cloudIds((Object) MAPPING.invokeExact(section));
            if (clouds == null) {
                return;
            }
            for (LongArrayList column : (LongArrayList[]) COLUMNS.invokeExact(section)) {
                if (column == null) {
                    continue;
                }
                for (int i = 0; i < column.size(); i++) {
                    long data = column.getLong(i);
                    if (data != 0L && clouds[(int) ID.invokeExact(data)]) {
                        column.set(i, (long) SET_SKY_LIGHT.invokeExact(data, FULL_LIGHT));
                    }
                }
            }
        } catch (Throwable e) {
            giveUp(e);
        }
    }

    /** Which numbers in the section stand for a cloud, null if there are none. */
    private static boolean[] cloudIds(Object mapping) throws Throwable {
        int size = (int) MAPPING_SIZE.invokeExact(mapping);
        boolean[] clouds = null;
        for (int id = 0; id < size; id++) {
            Object wrapper = (Object) WRAPPER.invokeExact(mapping, id);
            if ((Object) UNWRAP.invokeExact(wrapper) instanceof BlockState state && state.is(CloudSea.CLOUD.get())) {
                if (clouds == null) {
                    clouds = new boolean[size];
                }
                clouds[id] = true;
            }
        }
        return clouds;
    }

    /** The handle with a plain Object as the owner, as invokeExact needs it. */
    private static MethodHandle generic(MethodHandle handle, Class<?> result) {
        return handle.asType(handle.type().changeParameterType(0, Object.class).changeReturnType(result));
    }

    private static void giveUp(Throwable reason) {
        working = false;
        LogUtils.getLogger().warn("Cloud Sea cannot light far clouds in this version of Distant Horizons", reason);
    }
}
