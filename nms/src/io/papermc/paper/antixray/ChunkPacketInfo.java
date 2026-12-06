// SPDX-License-Identifier: Apache-2.0
package io.papermc.paper.antixray;

/**
 * Paper's obfuscation data of one chunk packet, which chunk writers pass on (null without
 * anti-xray). Soulshale never obfuscates ({@link ChunkPacketBlockController}), so none exists.
 */
public class ChunkPacketInfo<T> {
    protected ChunkPacketInfo() {}
}
