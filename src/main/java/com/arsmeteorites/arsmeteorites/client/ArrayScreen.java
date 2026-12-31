// SPDX-License-Identifier: LGPL-3.0-only
package com.arsmeteorites.arsmeteorites.client;

import com.arsmeteorites.arsmeteorites.common.ArrayControls;
import com.arsmeteorites.arsmeteorites.common.ArrayControls.Action;
import com.arsmeteorites.arsmeteorites.common.MeteoriteArray;
import com.arsmeteorites.arsmeteorites.common.MeteoriteArray.Size;
import com.arsmeteorites.arsmeteorites.common.MeteoriteArray.Tier;
import com.arsmeteorites.arsmeteorites.common.RecipeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.text.NumberFormat;
import java.util.Locale;
import java.util.UUID;
import java.util.function.IntConsumer;

/** Client view of a server-resolved brazier. The packet contains no editable world coordinates. */
public final class ArrayScreen extends Screen {
    private static final int W = 310, H = 224;
    private static final int GOLD = 0xffffd78b, WHITE = 0xfff2f1fa, MUTED = 0xffc1b8db;
    private static final int GREEN = 0xff8de1c6, WARNING = 0xffffa68c;
    private final NumberFormat format = NumberFormat.getIntegerInstance(Locale.US);
    private final UUID token;
    private int left, top, xOffset, zOffset, age;
    private CompoundTag data;
    private Size size;
    private Tier tier;
    private MeteoriteArray.Range range;
    private boolean help;

    private ArrayScreen(CompoundTag tag) {
        super(label("title"));
        token = UUID.fromString(tag.getStringOr("token", ""));
        update(tag);
    }

    public static void open(CompoundTag data) {
        var client = Minecraft.getInstance();
        if (client.screen instanceof ArrayScreen screen && screen.token.toString().equals(data.getStringOr("token", ""))) {
            if (data.getBooleanOr("refresh", false) && !screen.running()) return;
            screen.update(data);
            screen.rebuildWidgets();
        } else if (!data.getBooleanOr("refresh", false)) client.setScreen(new ArrayScreen(data));
    }

    private void update(CompoundTag tag) {
        data = tag;
        tier = Tier.values()[number("tier")];
        if (size == null || text("error").isEmpty() || running()) {
            size = Size.values()[number("size")];
            xOffset = number("x");
            zOffset = number("z");
        }
    }

    private String text(String key) { return data.getStringOr(key, ""); }
    private int number(String key) { return data.getIntOr(key, 0); }
    private boolean flag(String key) { return data.getBooleanOr(key, false); }
    private boolean running() { return number("radius") != 0; }
    private String amount(long value) { return format.format(value); }
    private static Component label(String key, Object... args) {
        return Component.translatable("arsmeteorites.array." + key, args);
    }

    private void send(Action action) {
        ClientPacketDistributor.sendToServer(new ArrayControls.Request(token, action, size, xOffset, zOffset));
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void tick() {
        if (running() && ++age % 20 == 0) send(Action.REFRESH);
    }

    private Button button(int x, int y, int w, Component name, Runnable click) {
        return addRenderableWidget(Button.builder(name, b -> click.run()).bounds(left + x, top + y, w, 17).build());
    }

    private void offset(int x, String axis, int value, IntConsumer set) {
        var box = new EditBox(font, left + x, top + 102, 40, 16, label(axis));
        box.setMaxLength(3);
        box.setFilter(s -> s.isEmpty() || s.equals("-") || s.matches("-?[0-9]{1,2}") &&
                Math.abs(Integer.parseInt(s)) <= MeteoriteArray.REACH);
        box.setValue(Integer.toString(value));
        box.setResponder(s -> set.accept(s.isEmpty() || s.equals("-") ? 0 : Integer.parseInt(s)));
        addRenderableWidget(box);
    }

    @Override protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        button(211, 5, 91, help ? CommonComponents.GUI_BACK : label("help"), () -> {
            help = !help;
            rebuildWidgets();
        });
        button(230, 199, 72, CommonComponents.GUI_DONE, this::onClose);
        if (help || running()) return;
        range = MeteoriteArray.range(size, number("low"), number("high"));
        for (var option : Size.values()) {
            int low = Math.max(option.min, number("low")), high = Math.min(option.max, number("high"));
            int index = option.ordinal();
            var name = label(option.key()).copy();
            if (low <= high) name.append(" " + low + "–" + high);
            if (size == option) name = Component.literal("◆ ").append(name);
            var button = button(8 + 99 * (index % 3), 57 + 20 * (index / 3), 96, name, () -> {
                size = option;
                rebuildWidgets();
            });
            button.active = tier.supports(option) && low <= high;
            Tier needed = Tier.BASIC;
            for (var candidate : Tier.values()) if (candidate.supports(option)) { needed = candidate; break; }
            button.setTooltip(Tooltip.create(label("unlock", tierName(needed), option.min, option.max)));
        }
        offset(27, "x", xOffset, n -> xOffset = n);
        offset(94, "z", zOffset, n -> zOffset = n);
        boolean legal = tier.supports(size) && range.maxSites() > 0 && !flag("busy") && !text("focus").isEmpty();
        button(8, 199, 97, label("save"), () -> send(Action.SAVE)).active = legal;
        button(108, 199, 119, label("start"), () -> send(Action.START)).active = legal && flag("tablet") && !flag("off");
    }

    private static Component tierName(Tier value) {
        return value == Tier.BASIC ? label("basic") : Component.literal(value.name());
    }

    private void line(GuiGraphicsExtractor g, int x, int y, int w, Component message, int color) {
        g.text(font, font.plainSubstrByWidth(message.getString(), w), left + x, top + y, color);
    }

    private void row(GuiGraphicsExtractor g, int y, Component message, int color) {
        line(g, 10, y, W - 20, message, color);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        g.fillGradient(left, top, left + W, top + H, 0xff302445, 0xff171729);
        g.fill(left + 8, top + 25, left + W - 8, top + 26, 0xff73579c);
        line(g, 10, 10, 195, label("header", tierName(tier)), GOLD);
        if (help) {
            int y = top + 32;
            for (var key : new String[]{"setup", "pylons", "automation"}) {
                for (var part : font.split(label(key), W - 20)) {
                    g.text(font, part, left + 10, y, key.equals("pylons") ? GOLD : WHITE);
                    y += 10;
                }
                y += 5;
            }
        } else {
            var id = Identifier.tryParse(text("focus"));
            Component name = id == null ? label("unknown") : id.equals(Identifier.withDefaultNamespace("air")) ?
                    label("stone") : BuiltInRegistries.ITEM.getValue(id).getDefaultInstance().getHoverName();
            row(g, 32, label("focus", name), WHITE);
            row(g, 44, text("survey").isEmpty() ? label("local") : label("survey",
                    RecipeRegistry.surveyName(Identifier.parse(text("survey")))), MUTED);
            if (running()) drawProgress(g);
            else drawPlan(g);
            row(g, 157, label("capacity", amount(tier.source), tier.sites), GOLD);
            String issue = !text("error").isEmpty() ? text("error") : flag("busy") ? "busy" :
                    flag("off") ? "off" : text("issue");
            if (issue.isEmpty() && !flag("tablet")) issue = "tablet";
            Component status = issue.isEmpty() ? label(running() ? "casting" : "ready") : label("wait." + issue);
            int y = top + 172;
            for (var part : font.split(status, W - 20)) {
                g.text(font, part, left + 10, y, issue.isEmpty() ? GREEN : WARNING);
                y += 10;
            }
        }
        super.extractRenderState(g, mx, my, delta);
    }

    private void drawPlan(GuiGraphicsExtractor g) {
        line(g, 11, 106, 15, label("x"), WHITE);
        line(g, 78, 106, 15, label("z"), WHITE);
        line(g, 142, 106, 158, label("offset"), MUTED);
        var base = BlockPos.of(data.getLongOr("anchor", 0));
        int max = Math.min(number("high"), size.max);
        row(g, 125, label("target", base.getX() + xOffset, base.getZ() + zOffset, base.getY() + 2 * max + 2), WHITE);
        double rate = data.getDoubleOr("rate", 0);
        row(g, 141, label("cost", amount((long) Math.ceil(rate * range.minSites())),
                amount((long) Math.ceil(rate * range.maxSites()))), GREEN);
    }

    private void drawProgress(GuiGraphicsExtractor g) {
        row(g, 62, label("outcome", label(text("shape")), number("radius")), GOLD);
        row(g, 76, label("center", BlockPos.of(data.getLongOr("center", 0)).toShortString()), MUTED);
        long paid = data.getLongOr("paid", 0), cost = data.getLongOr("cost", 0);
        int visited = number("visited"), total = number("volume");
        row(g, 95, label("payment", amount(paid), amount(cost)), WHITE);
        bar(g, 107, paid, cost, 0xffb78af4);
        row(g, 118, label("progress", amount(visited), amount(total)), WHITE);
        bar(g, 130, visited, total, GREEN);
        row(g, 140, label("placed", amount(number("placed")), amount(visited - number("placed"))), MUTED);
    }

    private void bar(GuiGraphicsExtractor g, int y, long value, long total, int color) {
        g.fill(left + 10, top + y, left + 300, top + y + 4, 0xff453955);
        g.fill(left + 10, top + y, left + 10 + (int) (290.0 * value / Math.max(total, 1)), top + y + 4, color);
    }
}
