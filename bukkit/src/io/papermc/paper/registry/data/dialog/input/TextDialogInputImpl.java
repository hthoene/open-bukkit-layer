// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.registry.data.dialog.input;

import com.google.common.base.Preconditions;
import net.kyori.adventure.text.Component;

/** A dialog's text input, Paper's class (plugins construct its builder directly). */
public record TextDialogInputImpl(
        String key,
        int width,
        Component label,
        boolean labelVisible,
        String initial,
        int maxLength,
        TextDialogInput.MultilineOptions multiline)
        implements TextDialogInput {

    public static final class BuilderImpl implements TextDialogInput.Builder {
        private final String key;
        private int width = 200;
        private final Component label;
        private boolean labelVisible = true;
        private String initial = "";
        private int maxLength = 32;
        private TextDialogInput.MultilineOptions multiline;

        public BuilderImpl(String key, Component label) {
            Preconditions.checkArgument(isValidInputName(key), "key must be a valid input name");
            this.key = key;
            this.label = label;
        }

        // Vanilla's macro variable name rule: letters, digits and underscores only.
        private static boolean isValidInputName(String key) {
            for (int i = 0; i < key.length(); i++) {
                char c = key.charAt(i);
                if (!Character.isLetterOrDigit(c) && c != '_') {
                    return false;
                }
            }
            return true;
        }

        @Override
        public TextDialogInput.Builder width(int width) {
            if (width < 1 || width > 1024) {
                throw new IllegalArgumentException("width must be between 1 and 1024, was " + width);
            }
            this.width = width;
            return this;
        }

        @Override
        public TextDialogInput.Builder labelVisible(boolean labelVisible) {
            this.labelVisible = labelVisible;
            return this;
        }

        @Override
        public TextDialogInput.Builder initial(String initial) {
            this.initial = initial;
            return this;
        }

        @Override
        public TextDialogInput.Builder maxLength(int maxLength) {
            if (maxLength <= 0) {
                throw new IllegalArgumentException("maxLength must be positive, was " + maxLength);
            }
            this.maxLength = maxLength;
            return this;
        }

        @Override
        public TextDialogInput.Builder multiline(TextDialogInput.MultilineOptions multiline) {
            this.multiline = multiline;
            return this;
        }

        @Override
        public TextDialogInput build() {
            Preconditions.checkState(
                    initial.length() <= maxLength,
                    "The initial value must be less than or equal to the maximum length.");
            return new TextDialogInputImpl(key, width, label, labelVisible, initial, maxLength, multiline);
        }
    }
}
