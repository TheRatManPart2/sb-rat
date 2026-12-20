package com.sbrat.compat;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Applies a mixin only on the Minecraft versions matching this Fabric version predicate (for example
 * {@code ">=26.3-alpha"}), for the rare target that moved between versions. Read by {@link MixinPlugin} and by
 * tools/check_mixins.py. Use the "-alpha" form so snapshots and release candidates count as the newer version.
 */
@Retention(RetentionPolicy.CLASS)
@Target(ElementType.TYPE)
public @interface OnlyOnMinecraft {
	String value();
}
