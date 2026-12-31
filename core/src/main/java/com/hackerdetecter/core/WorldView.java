package com.hackerdetecter.core;

/** Read-only access to the client's world, implemented by each platform adapter. */
public interface WorldView {
    BlockKind blockAt(int x, int y, int z);
}
