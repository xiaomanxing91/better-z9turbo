package com.iqoo.iostheme;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/** OriginOS declares getTileBgColor privately on the parent of its connection group. */
final class GroupColor {
    private final Object group;
    private final Method getter;

    GroupColor(Object group) throws NoSuchMethodException {
        this.group = group;
        getter = resolve(group.getClass());
        getter.setAccessible(true);
    }

    private static Method resolve(Class<?> type) throws NoSuchMethodException {
        for (Class<?> owner = type; owner != null; owner = owner.getSuperclass()) {
            try {
                Method method = owner.getDeclaredMethod("getTileBgColor");
                if (method.getReturnType() == int.class && !Modifier.isStatic(method.getModifiers()))
                    return method;
            } catch (NoSuchMethodException missing) {
                // Private methods are not inherited. Continue to the declaring class.
            }
        }
        throw new NoSuchMethodException(type.getName() + " hierarchy lacks int getTileBgColor()");
    }

    int read() throws ReflectiveOperationException {
        return (int) getter.invoke(group);
    }
}
