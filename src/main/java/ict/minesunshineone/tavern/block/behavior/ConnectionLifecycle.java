package ict.minesunshineone.tavern.block.behavior;

/** Pending links follow their CE definition across reloads and plugin shutdown. */
public interface ConnectionLifecycle {
    void clearPending(boolean refresh);
    boolean currentDefinition();
}
