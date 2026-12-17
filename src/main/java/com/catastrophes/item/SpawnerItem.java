package com.catastrophes.item;

import com.catastrophes.entity.BlackHoleEntity;
import com.catastrophes.entity.GiantRiftEntity;
import com.catastrophes.entity.SmallRiftEntity;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class SpawnerItem extends Item {
    public enum Kind { BLACK_HOLE, SMALL_RIFT, GIANT_RIFT }

    private final Kind kind;

    public SpawnerItem(Kind kind, Item.Properties properties) {
        super(properties);
        this.kind = kind;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        ServerLevel serverLevel = (ServerLevel) level;
        Vec3 at = Vec3.atCenterOf(context.getClickedPos().relative(context.getClickedFace()));
        switch (kind) {
            case BLACK_HOLE -> BlackHoleEntity.spawn(serverLevel, at.add(0.0D, 6.0D, 0.0D));
            case SMALL_RIFT -> SmallRiftEntity.spawn(serverLevel, at.add(0.0D, 1.5D, 0.0D), 600 + serverLevel.random.nextInt(600));
            case GIANT_RIFT -> GiantRiftEntity.open(serverLevel, at);
        }
        Player player = context.getPlayer();
        if (player == null || !player.getAbilities().instabuild) {
            context.getItemInHand().shrink(1);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.catastrophes.spawner.tip").withStyle(ChatFormatting.DARK_PURPLE));
    }
}
