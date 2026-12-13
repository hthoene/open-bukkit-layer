// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.registry.data.dialog.type;

import com.google.common.base.Preconditions;
import io.papermc.paper.registry.data.dialog.ActionButton;
import java.util.List;

/** A dialog of several action buttons, Paper's class (plugins construct its builder directly). */
public record MultiActionTypeImpl(List<ActionButton> actions, ActionButton exitAction, int columns)
        implements MultiActionType {
    public MultiActionTypeImpl {
        actions = List.copyOf(actions);
    }

    public static final class BuilderImpl implements MultiActionType.Builder {
        private final List<ActionButton> actions;
        private ActionButton exitAction;
        private int columns = 2;

        public BuilderImpl(List<ActionButton> actions) {
            Preconditions.checkArgument(!actions.isEmpty(), "actions cannot be empty");
            this.actions = actions;
        }

        @Override
        public MultiActionType.Builder exitAction(ActionButton exitAction) {
            this.exitAction = exitAction;
            return this;
        }

        @Override
        public MultiActionType.Builder columns(int columns) {
            if (columns <= 0) {
                throw new IllegalArgumentException("columns must be positive, was " + columns);
            }
            this.columns = columns;
            return this;
        }

        @Override
        public MultiActionType build() {
            return new MultiActionTypeImpl(actions, exitAction, columns);
        }
    }
}
