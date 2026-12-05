package ict.minesunshineone.tavern.effect;

import java.util.concurrent.atomic.*;
import java.util.function.Consumer;

/** JDK-only code injected into the server loader; pending completions retain no plugin callback. */
public final class PlayerRespawnBridge {
    public static final AtomicBoolean installed=new AtomicBoolean();
    public static final AtomicReference<Consumer<Object>> handler=new AtomicReference<>();
    private PlayerRespawnBridge(){ }
    public static Consumer<Object> wrap(Consumer<Object> original){
        if(handler.get()==null)return original;
        return actor->{try{restored(actor);}finally{if(original!=null)original.accept(actor);}};
    }
    public static void restored(Object actor){var callback=handler.get();if(callback!=null)callback.accept(actor);}
}
