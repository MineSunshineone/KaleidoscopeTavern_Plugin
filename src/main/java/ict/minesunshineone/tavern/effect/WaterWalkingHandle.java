package ict.minesunshineone.tavern.effect;

import java.util.UUID;

public interface WaterWalkingHandle extends AutoCloseable {
    void active(UUID id, boolean value);

    void disableAll();

    boolean ready();

    @Override
    void close();
}
