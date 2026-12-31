package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Constructor;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.helpers.IPlatformFluidHelper;
import mezz.jei.api.registration.IAdvancedRegistration;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IModIngredientRegistration;
import mezz.jei.api.registration.IModInfoRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.registration.IRuntimeRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import mezz.jei.api.runtime.config.IJeiConfigManager;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * A translated mod's recipe viewer plugin, built when the viewer first uses it. The viewer builds every plugin it finds by its annotation in its own mod
 * constructor, while mods are still being constructed. A 1.20.1 plugin that reads in its constructor what its mod's constructor set up (machines a mod
 * discovered from its config files) won that race on Forge; translated, its mod's constructor is slower and the plugin saw empty state. The loader
 * ({@code RecipeViewerPlugins1201}) moves the plugin annotation from the mod's class to a generated subclass of this one, which names that class: the
 * viewer builds the subclass at once, and the mod's plugin is built on the first call, when the viewer starts (all mods are constructed by then). Every
 * plugin method is handed to it, so the plugin behaves as it did.
 */
public abstract class LazyJeiPlugin implements IModPlugin {
    private final String className;
    private volatile IModPlugin target;

    protected LazyJeiPlugin(String className) {
        this.className = className;
    }

    /** The mod's own plugin, built on first use with its no-argument constructor. */
    public IModPlugin target() {
        IModPlugin t = target;
        if (t != null) return t;
        synchronized (this) {
            if (target == null) target = create(getClass().getClassLoader(), className);
            return target;
        }
    }

    static IModPlugin create(ClassLoader loader, String className) {
        try {
            Class<?> type = Class.forName(className, true, loader);
            Constructor<?> ctor = type.getDeclaredConstructor();
            ctor.trySetAccessible();
            return (IModPlugin) ctor.newInstance();
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw new IllegalStateException("Could not build the recipe viewer plugin " + className, e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not build the recipe viewer plugin " + className, e);
        }
    }

    @Override
    public ResourceLocation getPluginUid() {
        return target().getPluginUid();
    }

    @Override
    public void configureJei(mezz.jei.api.runtime.IJeiFeatures features) {
        target().configureJei(features);
    }

    @Override
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        target().registerItemSubtypes(registration);
    }

    @Override
    public <T> void registerFluidSubtypes(ISubtypeRegistration registration, IPlatformFluidHelper<T> platformFluidHelper) {
        target().registerFluidSubtypes(registration, platformFluidHelper);
    }

    @Override
    public void registerIngredients(IModIngredientRegistration registration) {
        target().registerIngredients(registration);
    }

    @Override
    public void registerExtraIngredients(mezz.jei.api.registration.IExtraIngredientRegistration registration) {
        target().registerExtraIngredients(registration);
    }

    @Override
    public void registerIngredientAliases(mezz.jei.api.registration.IIngredientAliasRegistration registration) {
        target().registerIngredientAliases(registration);
    }

    @Override
    public void registerAdvancedSearch(mezz.jei.api.registration.IAdvancedSearchRegistration registration) {
        target().registerAdvancedSearch(registration);
    }

    @Override
    public void registerModInfo(IModInfoRegistration modAliasRegistration) {
        target().registerModInfo(modAliasRegistration);
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        target().registerCategories(registration);
    }

    @Override
    public void registerVanillaCategoryExtensions(IVanillaCategoryExtensionRegistration registration) {
        target().registerVanillaCategoryExtensions(registration);
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        target().registerRecipes(registration);
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        target().registerRecipeTransferHandlers(registration);
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        target().registerRecipeCatalysts(registration);
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        target().registerGuiHandlers(registration);
    }

    @Override
    public void registerAdvanced(IAdvancedRegistration registration) {
        target().registerAdvanced(registration);
    }

    @Override
    public void registerRuntime(IRuntimeRegistration registration) {
        target().registerRuntime(registration);
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        target().onRuntimeAvailable(jeiRuntime);
    }

    /** Newer viewers than the API this layer compiles against call this too: handed on by name, where the plugin has it. */
    public void onRuntimeRefreshed() {
        try {
            IModPlugin t = target();
            Declared.publicMethod(t.getClass(), "onRuntimeRefreshed").invoke(t);
        } catch (NoSuchMethodException e) {
            // an older viewer's plugin: nothing to call
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error err) throw err;
            throw new IllegalStateException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void onRuntimeUnavailable() {
        target().onRuntimeUnavailable();
    }

    @Override
    public void onConfigManagerAvailable(IJeiConfigManager configManager) {
        target().onConfigManagerAvailable(configManager);
    }

    @Override
    public String toString() {
        return className + " (built on first use)";
    }
}
