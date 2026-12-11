/* The example's soulshale.lifecycle table: static C data pointing at a Go function. */
/* SPDX-License-Identifier: Apache-2.0 */
#include "_cgo_export.h"

const SoulLifecycle *example_lifecycle(void) {
    static SoulLifecycle table;
    table.size = sizeof table;
    table.major = SOUL_LIFECYCLE_MAJOR;
    table.minor = 0;
    table.data_dir = exampleDataDir;
    return &table;
}
