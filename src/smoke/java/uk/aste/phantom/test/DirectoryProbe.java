package uk.aste.phantom.test;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.network.chat.Component;
import com.mojang.authlib.GameProfile;

/** Runs without Phantom Rework to prove each project's directory translations are independent. */
public final class DirectoryProbe implements ModInitializer {
    private boolean done;
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (done || server.getTickCount() < 20) return;
            done = true;
            try {
                if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("phantom_rework")) throw new AssertionError("Phantom must be absent");
                var original = ClientInformation.createDefault();
                var fields = ClientInformation.class.getRecordComponents();
                var args = new Object[fields.length]; var types = new Class<?>[fields.length];
                for (int i=0;i<fields.length;i++) { types[i]=fields[i].getType(); args[i]=fields[i].getAccessor().invoke(original); if(fields[i].getName().equals("language")) args[i]="zh_cn"; }
                var player = new ServerPlayer(server, server.overworld(), new GameProfile(java.util.UUID.randomUUID(), "DirectoryProbe"), ClientInformation.class.getDeclaredConstructor(types).newInstance(args));
                var method = Class.forName("uk.aste.kqc.SettingsMenu").getDeclaredMethod("projects", ServerPlayer.class); method.setAccessible(true);
                var names = new java.util.HashSet<String>();
                for(Object project : (java.util.List<?>)method.invoke(null,player)) {
                    var title=project.getClass().getDeclaredMethod("title");title.setAccessible(true);
                    names.add(((Component)title.invoke(project)).getString());
                }
                for(String name : new String[]{"苹果附魔","食物平衡","蘑菇能量","杀手皇后苦力怕"}) if(!names.contains(name)) throw new AssertionError("Missing localized project: "+name+" in "+names);
                System.out.println("DIRECTORY_WITHOUT_PHANTOM_PASS " + names);
            } catch(Throwable e) { System.out.println("DIRECTORY_WITHOUT_PHANTOM_FAIL");e.printStackTrace(); }
            server.halt(false);
        });
    }
}
