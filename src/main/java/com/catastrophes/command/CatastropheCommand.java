package com.catastrophes.command;

import com.catastrophes.Config;
import com.catastrophes.battle.BattleManager;
import com.catastrophes.battle.Stage;
import com.catastrophes.net.ModNetwork;
import com.catastrophes.net.Packets;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.SharedSuggestionProvider;
import com.catastrophes.entity.BlackHoleEntity;
import com.catastrophes.entity.GiantRiftEntity;
import com.catastrophes.entity.SmallRiftEntity;
import com.catastrophes.story.StoryData;
import com.catastrophes.story.StoryManager;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;

public class CatastropheCommand {
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("catastrophe")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("blackhole")
                        .executes(c -> blackHole(c.getSource(), c.getSource().getPosition().add(0.0D, 6.0D, 0.0D)))
                        .then(Commands.argument("pos", Vec3Argument.vec3())
                                .executes(c -> blackHole(c.getSource(), Vec3Argument.getVec3(c, "pos")))))
                .then(Commands.literal("smallrift")
                        .executes(c -> smallRift(c.getSource(), c.getSource().getPosition().add(0.0D, 1.5D, 0.0D)))
                        .then(Commands.argument("pos", Vec3Argument.vec3())
                                .executes(c -> smallRift(c.getSource(), Vec3Argument.getVec3(c, "pos")))))
                .then(Commands.literal("giantrift")
                        .executes(c -> giantRift(c.getSource())))
                .then(Commands.literal("visitor")
                        .executes(c -> visitor(c.getSource())))
                .then(Commands.literal("battle")
                        .then(Commands.literal("start")
                                .executes(c -> battleStart(c.getSource(), Stage.COLOSSUS))
                                .then(Commands.argument("stage", StringArgumentType.word())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(stageNames(), b))
                                        .executes(c -> battleStart(c.getSource(), stage(c.getArgument("stage", String.class))))))
                        .then(Commands.literal("stage")
                                .then(Commands.argument("stage", StringArgumentType.word())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(stageNames(), b))
                                        .executes(c -> battleStage(c.getSource(), stage(c.getArgument("stage", String.class))))))
                        .then(Commands.literal("abort").executes(c -> battleAbort(c.getSource()))))
                .then(Commands.literal("fnf").executes(c -> fnf(c.getSource())))
                .then(Commands.literal("restore").executes(c -> restore(c.getSource())))
                .then(Commands.literal("story")
                        .then(Commands.literal("status").executes(c -> status(c.getSource())))
                        .then(Commands.literal("reset").executes(c -> reset(c.getSource())))
                        .then(Commands.literal("start")
                                .then(Commands.literal("small").executes(c -> startSmall(c.getSource())))
                                .then(Commands.literal("giant").executes(c -> startGiant(c.getSource()))))));
    }

    private static int blackHole(CommandSourceStack source, Vec3 pos) {
        BlackHoleEntity.spawn(source.getLevel(), pos);
        source.sendSuccess(() -> Component.translatable("command.catastrophes.blackhole"), true);
        return 1;
    }

    private static int smallRift(CommandSourceStack source, Vec3 pos) {
        SmallRiftEntity.spawn(source.getLevel(), pos, 900);
        source.sendSuccess(() -> Component.translatable("command.catastrophes.smallrift"), true);
        return 1;
    }

    private static int giantRift(CommandSourceStack source) {
        GiantRiftEntity.open(source.getLevel(), source.getPosition());
        source.sendSuccess(() -> Component.translatable("command.catastrophes.giantrift"), true);
        return 1;
    }

    private static int visitor(CommandSourceStack source) throws CommandSyntaxException {
        boolean ok = StoryManager.spawnVisitor(source.getLevel(), source.getPlayerOrException());
        source.sendSuccess(() -> Component.translatable(ok ? "command.catastrophes.visitor" : "command.catastrophes.visitor.fail"), true);
        return ok ? 1 : 0;
    }

    private static int status(CommandSourceStack source) {
        ServerLevel level = source.getServer().overworld();
        StoryData data = StoryData.get(level);
        long day = level.getDayTime() / 24000L;
        String text = "day=" + day + " smallRiftDay=" + Config.SMALL_RIFT_DAY.get()
                + " smallRifts=" + data.smallRifts + " giant=" + data.giant + " defeated=" + data.defeated;
        source.sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static int reset(CommandSourceStack source) {
        StoryData.get(source.getServer().overworld()).reset();
        source.sendSuccess(() -> Component.translatable("command.catastrophes.reset"), true);
        return 1;
    }

    private static int startSmall(CommandSourceStack source) {
        ServerLevel level = source.getServer().overworld();
        StoryManager.startSmallRifts(level, StoryData.get(level));
        return 1;
    }

    private static int startGiant(CommandSourceStack source) {
        ServerLevel level = source.getServer().overworld();
        StoryManager.openGiant(level, StoryData.get(level));
        return 1;
    }

    private static java.util.List<String> stageNames() {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (Stage s : Stage.values()) {
            out.add(s.name().toLowerCase(java.util.Locale.ROOT));
        }
        return out;
    }

    private static Stage stage(String name) {
        for (Stage s : Stage.values()) {
            if (s.name().equalsIgnoreCase(name)) {
                return s;
            }
        }
        return Stage.COLOSSUS;
    }

    private static int battleStart(CommandSourceStack source, Stage stage) {
        ServerLevel level = source.getLevel();
        Vec3 pos = source.getPosition().add(0.0D, 0.0D, 18.0D);
        boolean ok = BattleManager.startTest(level, pos, stage);
        source.sendSuccess(() -> Component.literal(ok ? "Battle started at stage " + stage.name() : "A battle is already running"), true);
        return ok ? 1 : 0;
    }

    private static int battleStage(CommandSourceStack source, Stage stage) {
        if (!BattleManager.isActive()) {
            source.sendFailure(Component.literal("No battle is running"));
            return 0;
        }
        BattleManager.jumpTo(stage);
        source.sendSuccess(() -> Component.literal("Jumped to " + stage.name()), true);
        return 1;
    }

    private static int battleAbort(CommandSourceStack source) {
        BattleManager.abort();
        source.sendSuccess(() -> Component.literal("Battle aborted"), true);
        return 1;
    }

    private static int fnf(CommandSourceStack source) throws CommandSyntaxException {
        ModNetwork.send(source.getPlayerOrException(), new Packets.FnfStart(true));
        return 1;
    }

    private static int restore(CommandSourceStack source) {
        int n = BattleManager.restoreErased(source.getLevel());
        source.sendSuccess(() -> Component.literal("Restoring " + n + " chunks from the erase snapshots"), true);
        return 1;
    }
}
