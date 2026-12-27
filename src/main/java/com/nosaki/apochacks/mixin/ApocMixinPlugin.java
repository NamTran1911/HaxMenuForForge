package com.nosaki.apochacks.mixin;

import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * Runtime-safe Mixin plugin that checks whether Oculus/Iris is loaded
 * before enabling optional shader-uniform guard mixins.
 */
public class ApocMixinPlugin implements IMixinConfigPlugin {
    private static final Logger LOGGER = LoggerFactory.getLogger("ApocHacks-Mixins");
    private static final String OCULUS_CLASS_LEGACY = "net/coderbot/iris/uniforms/CommonUniforms.class";
    private static final String OCULUS_CLASS_MODERN = "net/irisshaders/iris/uniforms/CommonUniforms.class";

    private boolean oculusLegacyPresent = false;
    private boolean oculusModernPresent = false;

    @Override
    public void onLoad(String mixinPackage) {
        ClassLoader cl = ApocMixinPlugin.class.getClassLoader();
        oculusLegacyPresent = cl.getResource(OCULUS_CLASS_LEGACY) != null;
        oculusModernPresent = cl.getResource(OCULUS_CLASS_MODERN) != null;
        if (oculusLegacyPresent) {
            LOGGER.info("Detected Oculus/Iris (net.coderbot.iris); enabling shader blindness/darkness uniform guard.");
        } else if (oculusModernPresent) {
            LOGGER.info("Detected Iris/Oculus (net.irisshaders.iris); enabling shader blindness/darkness uniform guard.");
        } else {
            LOGGER.info("Oculus/Iris not detected; skipping optional shader uniform mixins cleanly.");
        }
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.endsWith("OculusLegacyUniformsMixin")) {
            return oculusLegacyPresent;
        }
        if (mixinClassName.endsWith("OculusModernUniformsMixin")) {
            return oculusModernPresent;
        }
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
