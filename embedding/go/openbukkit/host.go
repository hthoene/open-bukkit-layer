// Package openbukkit is a thin host for plugin libraries of the C plugin interface (the Open
// Bukkit Layer or any other), on the bindings cgo generates from soulshale.h.
//
// A host opens the library, hands it the root table, then runs its hooks:
//
//	host := openbukkit.NewHost(func(plugin, level uint32, message string) { log.Print(message) })
//	host.Provide("soulshale.lifecycle", 1, 0, lifecycleTable)
//	plugin, err := openbukkit.Open("libhello.so")
//	err = plugin.Load(host, 1)
//	err = plugin.Enable(nil)
//	err = plugin.Disable(nil)
//
// Memory: interface tables live in C memory (C.malloc or static C data) and stay valid while the
// plugin may use them; Go memory never goes to the plugin. Strings from the plugin are borrowed
// for the call and copied by Text. Interface tables are built in the host's own cgo code from
// //export functions (see ../example). The library stays loaded until the process ends.
//
// SPDX-License-Identifier: Apache-2.0
package openbukkit

/*
#cgo CFLAGS: -I${SRCDIR}/../../include
#cgo linux LDFLAGS: -ldl
#include <stdlib.h>
#include "shim.h"
*/
import "C"

import (
	"fmt"
	"sync"
	"unsafe"
)

// ABIMajor is the major version of the C plugin interface.
const ABIMajor = 1

// Status codes of the plugin interface.
const (
	StatusOK             = int32(C.SOUL_STATUS_OK)
	StatusError          = int32(C.SOUL_STATUS_ERROR)
	StatusNotFound       = int32(C.SOUL_STATUS_NOT_FOUND)
	StatusBufferTooSmall = int32(C.SOUL_STATUS_BUFFER_TOO_SMALL)
)

type table struct {
	ptr   unsafe.Pointer
	minor uint16
}

// Host is the root table (SoulHostRoot) and the interface tables a host offers.
type Host struct {
	log    func(plugin, level uint32, message string)
	root   *C.SoulHostRoot
	mu     sync.Mutex
	tables map[string]table
}

var hosts sync.Map // plugin id -> *Host

// NewHost creates the root table; log receives the plugins' messages.
func NewHost(log func(plugin, level uint32, message string)) *Host {
	return &Host{log: log, root: C.ob_root_new(0), tables: map[string]table{}}
}

// Provide offers an interface table under its name and major version. Every slot the table
// leaves null answers StatusUnsupported.
func (h *Host) Provide(name string, major, minor uint16, ptr unsafe.Pointer) {
	C.ob_fill_unsupported(ptr)
	h.mu.Lock()
	defer h.mu.Unlock()
	h.tables[fmt.Sprintf("%s/%d", name, major)] = table{ptr, minor}
}

// Fail records this thread's last error for last_error and returns StatusError.
func (h *Host) Fail(message string) int32 {
	cmessage := C.CString(message)
	defer C.free(unsafe.Pointer(cmessage))
	C.ob_set_error(cmessage)
	return StatusError
}

// Ok clears this thread's last error (last_error answers StatusNotFound after a successful call)
// and returns StatusOK: the end of a callback that succeeded.
func Ok() int32 {
	C.ob_clear_error()
	return StatusOK
}

// Close frees the root table; only after every plugin of the host stopped.
func (h *Host) Close() {
	C.free(unsafe.Pointer(h.root))
	h.root = nil
}

// Text copies a string the plugin passed (a SoulStr's ptr and len).
func Text(ptr unsafe.Pointer, length uintptr) string {
	if length == 0 {
		return ""
	}
	return C.GoStringN((*C.char)(ptr), C.int(length))
}

// WriteText writes a string result into the plugin's SoulStrBuf and returns the call's status:
// StatusOK (see Ok), or StatusBufferTooSmall with the needed length when it does not fit.
func WriteText(out unsafe.Pointer, value string) int32 {
	buf := (*C.SoulStrBuf)(out)
	buf.len = C.size_t(len(value))
	if uintptr(len(value)) > uintptr(buf.cap) {
		cmessage := C.CString("the buffer is too small")
		defer C.free(unsafe.Pointer(cmessage))
		C.ob_set_error(cmessage)
		return StatusBufferTooSmall
	}
	copy(unsafe.Slice((*byte)(unsafe.Pointer(buf.ptr)), len(value)), value)
	return Ok()
}

func hostOf(plugin C.SoulPluginId) *Host {
	h, _ := hosts.Load(uint32(plugin))
	host, _ := h.(*Host)
	return host
}

//export goSoulInterface
func goSoulInterface(plugin C.SoulPluginId, name C.SoulStr, major, minMinor C.uint16_t, minorOut *C.uint16_t) unsafe.Pointer {
	h := hostOf(plugin)
	if h == nil {
		return nil
	}
	h.mu.Lock()
	t, ok := h.tables[fmt.Sprintf("%s/%d", Text(unsafe.Pointer(name.ptr), uintptr(name.len)), major)]
	h.mu.Unlock()
	if !ok || t.minor < uint16(minMinor) {
		return nil
	}
	if minorOut != nil {
		*minorOut = C.uint16_t(t.minor)
	}
	return t.ptr
}

//export goSoulLog
func goSoulLog(plugin C.SoulPluginId, level C.uint32_t, message C.SoulStr) {
	if h := hostOf(plugin); h != nil {
		h.log(uint32(plugin), uint32(level), Text(unsafe.Pointer(message.ptr), uintptr(message.len)))
	}
}

// Plugin is a loaded plugin library and its SoulPluginInfo.
type Plugin struct {
	info *C.SoulPluginInfo
}

// Open loads a plugin library and reads its SoulPluginInfo.
func Open(path string) (*Plugin, error) {
	cpath := C.CString(path)
	defer C.free(unsafe.Pointer(cpath))
	var cerr *C.char
	info := C.ob_open(cpath, &cerr)
	if info == nil || info.abi_major != ABIMajor {
		reason := "not a plugin library of ABI 1"
		if cerr != nil {
			reason = C.GoString(cerr)
		}
		return nil, fmt.Errorf("%s: %s", path, reason)
	}
	return &Plugin{info}, nil
}

// Load runs the plugin's load hook with the host's root table under the given plugin id.
func (p *Plugin) Load(h *Host, id uint32) error {
	hosts.Store(id, h)
	return check("load", C.ob_load(p.info, h.root, C.SoulPluginId(id)))
}

// Enable runs the plugin's enable hook; ctx is the host's context of the callback (may be nil).
func (p *Plugin) Enable(ctx unsafe.Pointer) error {
	return check("enable", C.ob_lifecycle(p.info.enable, (*C.SoulContext)(ctx)))
}

// Disable runs the plugin's disable hook.
func (p *Plugin) Disable(ctx unsafe.Pointer) error {
	return check("disable", C.ob_lifecycle(p.info.disable, (*C.SoulContext)(ctx)))
}

func check(hook string, status C.SoulStatus) error {
	if int32(status) != StatusOK {
		return fmt.Errorf("the plugin's %s failed with status %d", hook, int32(status))
	}
	return nil
}
