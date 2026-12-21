package com.catastrophes.client;

import com.catastrophes.net.ModNetwork;
import com.catastrophes.net.Packets;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class ChoiceScreen extends Screen {
    private final String key;
    private final String title;
    private final String yes;
    private final String no;

    public ChoiceScreen(String key, String title, String yes, String no) {
        super(Component.literal(title));
        this.key = key;
        this.title = title;
        this.yes = yes;
        this.no = no;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int y = this.height / 2 + 20;
        this.addRenderableWidget(Button.builder(Component.literal(yes), b -> answer(true)).bounds(cx - 110, y, 100, 24).build());
        this.addRenderableWidget(Button.builder(Component.literal(no), b -> answer(false)).bounds(cx + 10, y, 100, 24).build());
    }

    private void answer(boolean value) {
        ModNetwork.sendToServer(new Packets.ChoiceResult(key, value));
        this.onClose();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fill(0, 0, this.width, this.height, 0xB0000000);
        g.drawCenteredString(this.font, Component.literal(title), this.width / 2, this.height / 2 - 20, 0xFFE8E8FF);
        super.render(g, mouseX, mouseY, partial);
    }
}
