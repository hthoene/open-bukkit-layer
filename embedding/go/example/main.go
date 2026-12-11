// Example host: loads a plugin library, offers it soulshale.lifecycle with its data folder, runs
// its load, enable and disable hooks and stops. Usage: go run ./example <plugin library>
//
// SPDX-License-Identifier: Apache-2.0
package main

/*
#cgo CFLAGS: -I${SRCDIR}/../../include
#include "soulshale.h"
const SoulLifecycle *example_lifecycle(void);
*/
import "C"

import (
	"fmt"
	"os"
	"unsafe"

	"github.com/hthoene/open-bukkit-layer/embedding/go/openbukkit"
)

//export exampleDataDir
func exampleDataDir(plugin C.SoulPluginId, out *C.SoulStrBuf) C.SoulStatus {
	return C.SoulStatus(openbukkit.WriteText(unsafe.Pointer(out), "plugins/hello/"))
}

func main() {
	if err := run(os.Args[1]); err != nil {
		fmt.Fprintln(os.Stderr, err)
		os.Exit(1)
	}
	fmt.Println("host stopped")
}

func run(path string) error {
	host := openbukkit.NewHost(func(plugin, level uint32, message string) {
		fmt.Printf("[plugin %d] %s\n", plugin, message)
	})
	defer host.Close()
	host.Provide(C.SOUL_LIFECYCLE_NAME, C.SOUL_LIFECYCLE_MAJOR, 0, unsafe.Pointer(C.example_lifecycle()))
	plugin, err := openbukkit.Open(path)
	if err != nil {
		return err
	}
	if err := plugin.Load(host, 1); err != nil {
		return err
	}
	if err := plugin.Enable(nil); err != nil {
		return err
	}
	return plugin.Disable(nil)
}
