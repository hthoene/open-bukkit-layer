// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.plugin.lifecycle.event.registrar;

import io.papermc.paper.plugin.lifecycle.event.LifecycleEventOwner;

/**
 * A registrar event, under Paper's name: plugin managers (PlugManX) make one with the server's
 * command registrar to fire a plugin's {@code COMMANDS} handlers again through
 * {@code LifecycleEventRunner}, which sets each handler's owner on the registrar.
 */
public class RegistrarEventImpl<R extends PaperRegistrar<? super O>, O extends LifecycleEventOwner>
        implements RegistrarEvent<R> {
    private final R registrar;
    private final Class<? extends O> ownerClass;

    public RegistrarEventImpl(R registrar, Class<? extends O> ownerClass) {
        this.registrar = registrar;
        this.ownerClass = ownerClass;
    }

    @Override
    public R registrar() {
        return registrar;
    }

    /** The owner of the handler about to run, on the registrar. */
    public final void setOwner(O owner) {
        registrar.setCurrentContext(owner);
    }

    /** The owner as this event's owner type; null when it is of another type. */
    public final O castOwner(LifecycleEventOwner owner) {
        return ownerClass.isInstance(owner) ? ownerClass.cast(owner) : null;
    }

    public void invalidate() {
        registrar.invalidate();
    }

    @Override
    public String toString() {
        return "RegistrarEventImpl{registrar=" + registrar + ", ownerClass=" + ownerClass + "}";
    }

    /** A registrar event that fires again on reloads. */
    public static class ReloadableImpl<R extends PaperRegistrar<? super O>, O extends LifecycleEventOwner>
            extends RegistrarEventImpl<R, O> implements ReloadableRegistrarEvent<R> {
        private final ReloadableRegistrarEvent.Cause cause;

        public ReloadableImpl(R registrar, Class<? extends O> ownerClass, ReloadableRegistrarEvent.Cause cause) {
            super(registrar, ownerClass);
            this.cause = cause;
        }

        @Override
        public ReloadableRegistrarEvent.Cause cause() {
            return cause;
        }

        @Override
        public String toString() {
            return "ReloadableImpl{cause=" + cause + ", " + super.toString() + "}";
        }
    }
}
