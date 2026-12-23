package com.rix.mugenx.core.extensioncompat

import uy.kohesive.injekt.api.InjektRegistrar
import uy.kohesive.injekt.api.InjektionException
import uy.kohesive.injekt.api.TypeReference
import java.lang.reflect.Type
import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe Injekt registry: singletons are created once even when several extensions ask for
 * them at the same time (the library's default registry can create them twice). Keyed, per-thread
 * and logger factories are not used by extensions and are kept minimal.
 */
internal class ConcurrentRegistrar : InjektRegistrar {
    private val factories = ConcurrentHashMap<Type, () -> Any>()
    private val keyedFactories = ConcurrentHashMap<Type, (Any) -> Any>()
    private val perThread = ThreadLocal.withInitial { HashMap<Type, Any>() }

    override fun <T : Any> addSingleton(forType: TypeReference<T>, singleInstance: T) {
        factories[forType.type] = { singleInstance }
    }

    override fun <R : Any> addSingletonFactory(forType: TypeReference<R>, factoryCalledOnce: () -> R) {
        val value = lazy(LazyThreadSafetyMode.SYNCHRONIZED) { factoryCalledOnce() }
        factories[forType.type] = { value.value }
    }

    override fun <R : Any> addFactory(forType: TypeReference<R>, factoryCalledEveryTime: () -> R) {
        factories[forType.type] = factoryCalledEveryTime
    }

    override fun <R : Any> addPerThreadFactory(forType: TypeReference<R>, factoryCalledOncePerThread: () -> R) {
        factories[forType.type] = { perThread.get()!!.getOrPut(forType.type) { factoryCalledOncePerThread() } }
    }

    @Suppress("UNCHECKED_CAST")
    override fun <R : Any, K : Any> addPerKeyFactory(forType: TypeReference<R>, factoryCalledPerKey: (K) -> R) {
        val values = ConcurrentHashMap<Any, Any>()
        keyedFactories[forType.type] = { key -> values.getOrPut(key) { factoryCalledPerKey(key as K) } }
    }

    @Suppress("UNCHECKED_CAST")
    override fun <R : Any, K : Any> addPerThreadPerKeyFactory(forType: TypeReference<R>, factoryCalledPerKeyPerThread: (K) -> R) {
        val values = ThreadLocal.withInitial { HashMap<Any, Any>() }
        keyedFactories[forType.type] = { key -> values.get()!!.getOrPut(key) { factoryCalledPerKeyPerThread(key as K) } }
    }

    override fun <R : Any> addLoggerFactory(forLoggerType: TypeReference<R>, factoryByName: (String) -> R, factoryByClass: (Class<Any>) -> R) {
    }

    override fun <O : Any, T : O> addAlias(existingRegisteredType: TypeReference<T>, otherAncestorOrInterface: TypeReference<O>) {
        factories[existingRegisteredType.type]?.let { factories[otherAncestorOrInterface.type] = it }
        keyedFactories[existingRegisteredType.type]?.let { keyedFactories[otherAncestorOrInterface.type] = it }
    }

    override fun <T : Any> hasFactory(forType: TypeReference<T>): Boolean =
        factories.containsKey(forType.type) || keyedFactories.containsKey(forType.type)

    @Suppress("UNCHECKED_CAST")
    override fun <R : Any> getInstance(forType: Type): R =
        (factories[forType] ?: throw InjektionException("No registered instance or factory for type $forType")).invoke() as R

    @Suppress("UNCHECKED_CAST")
    override fun <R : Any> getInstanceOrElse(forType: Type, default: R): R = factories[forType]?.invoke() as R? ?: default

    @Suppress("UNCHECKED_CAST")
    override fun <R : Any> getInstanceOrElse(forType: Type, default: () -> R): R = factories[forType]?.invoke() as R? ?: default()

    @Suppress("UNCHECKED_CAST")
    override fun <R : Any> getInstanceOrNull(forType: Type): R? = factories[forType]?.invoke() as R?

    @Suppress("UNCHECKED_CAST")
    override fun <R : Any, K : Any> getKeyedInstance(forType: Type, key: K): R =
        (keyedFactories[forType] ?: throw InjektionException("No registered keyed factory for type $forType")).invoke(key) as R

    @Suppress("UNCHECKED_CAST")
    override fun <R : Any, K : Any> getKeyedInstanceOrElse(forType: Type, key: K, default: R): R =
        keyedFactories[forType]?.invoke(key) as R? ?: default

    @Suppress("UNCHECKED_CAST")
    override fun <R : Any, K : Any> getKeyedInstanceOrElse(forType: Type, key: K, default: () -> R): R =
        keyedFactories[forType]?.invoke(key) as R? ?: default()

    @Suppress("UNCHECKED_CAST")
    override fun <R : Any, K : Any> getKeyedInstanceOrNull(forType: Type, key: K): R? =
        keyedFactories[forType]?.invoke(key) as R?

    override fun <R : Any> getLogger(expectedLoggerType: Type, byName: String): R =
        throw InjektionException("No logger factory registered")

    override fun <R : Any, T : Any> getLogger(expectedLoggerType: Type, forClass: Class<T>): R =
        throw InjektionException("No logger factory registered")
}
