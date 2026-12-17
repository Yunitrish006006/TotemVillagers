package dev.totem.villagers.mixin.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.totem.villagers.client.TradeSnapshotClient;
import dev.totem.villagers.network.TradeSnapshotPayload;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;
import java.util.stream.Collectors;

/** Renders a compact, localised read-only work summary inside the vanilla trade screen. */
@Mixin(MerchantScreen.class)
abstract class MerchantScreenTradeSnapshotMixin extends AbstractContainerScreen<MerchantMenu> implements dev.totem.villagers.client.TradeViewSelection {
    private static final int PANEL_WIDTH = 89;
    private static final int INVENTORY_PANEL_WIDTH = 170;
    private boolean detailsOpen;
    private static final int SLOT_SIZE = 18;

    @Shadow
    private int selectedOfferIndex;
    @Shadow private ScrollableLayout tradeArea;
    private int pendingScroll = -1;
    public int selectedTrade() { return selectedOfferIndex; }
    public int scrollOffset() { return tradeArea == null ? Math.max(0, pendingScroll) : (int) (tradeArea.getScrollAmount() / 20); }
    public boolean detailsOpen() { return detailsOpen; }
    public void setTradeView(int selected, int scroll, boolean details) {
        selectedOfferIndex = Math.max(0, Math.min(selected, Math.max(0, getMenu().getOffers().size() - 1)));
        pendingScroll = Math.max(0, Math.min(scroll, 64));
        detailsOpen = details;
        applyPendingScroll();
    }

    private void applyPendingScroll() {
        if (pendingScroll >= 0 && tradeArea != null) {
            tradeArea.setScrollAmount(pendingScroll * 20.0);
            pendingScroll = -1;
        }
    }

    private MerchantScreenTradeSnapshotMixin() {
        super(null, null, null);
    }

    @Inject(method = "extractContents", at = @At("HEAD"), cancellable = true)
    private void renderDetailsPage(GuiGraphicsExtractor graphics, CallbackInfo callback) {
        applyPendingScroll();
        var snapshot = TradeSnapshotClient.snapshot(getMenu().containerId);
        if (!detailsOpen || snapshot.isEmpty()) return;
        callback.cancel();
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF383838);
        graphics.fill(leftPos + 2, topPos + 2, leftPos + imageWidth - 2, topPos + imageHeight - 2, 0xFF242424);
        drawTab(graphics);
        drawPersonalInventory(graphics, snapshot.get(), graphics.mouseX(), graphics.mouseY());
        TradeSnapshotClient.selectedOffer(getMenu().containerId, selectedOfferIndex).ifPresent(offer -> drawWorkSummary(graphics, offer));
    }

    @Inject(method = "extractContents", at = @At("TAIL"))
    private void renderInfoTab(GuiGraphicsExtractor graphics, CallbackInfo callback) {
        if (!detailsOpen && TradeSnapshotClient.snapshot(getMenu().containerId).isPresent()) drawTab(graphics);
    }

    private void drawTab(GuiGraphicsExtractor graphics) {
        graphics.fill(leftPos + 5, topPos + 3, leftPos + 94, topPos + 17, 0xFF545454);
        var label = Component.translatable(detailsOpen ? "gui.totem_villagers.back_to_trades" : "gui.totem_villagers.villager_info");
        graphics.text(font, label, leftPos + 49 - font.width(label) / 2, topPos + 5, 0xFFFFFFFF);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void switchPage(net.minecraft.client.input.MouseButtonEvent event, boolean doubled,
                            org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> callback) {
        if (TradeSnapshotClient.snapshot(getMenu().containerId).isEmpty()) return;
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && event.x() >= leftPos + 5 && event.x() < leftPos + 94
                && event.y() >= topPos + 3 && event.y() < topPos + 17) {
            detailsOpen = !detailsOpen;
            callback.setReturnValue(true);
        } else if (detailsOpen) callback.setReturnValue(true);
    }

    @Override public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        return detailsOpen || super.mouseReleased(event);
    }
    @Override public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double x, double y) {
        return detailsOpen || super.mouseDragged(event, x, y);
    }
    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        return detailsOpen || super.mouseScrolled(x, y, horizontal, vertical);
    }
    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void ignoreDetailsKey(net.minecraft.client.input.KeyEvent event,
                                  org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> callback) {
        if (!detailsOpen) return;
        if (event.key() == 256) detailsOpen = false;
        callback.setReturnValue(true);
    }

    private int paragraph(GuiGraphicsExtractor graphics, Component text, int x, int y, int colour) {
        for (var line : font.split(text, PANEL_WIDTH)) {
            graphics.text(font, line, x, y, colour);
            y += font.lineHeight + 2;
        }
        return y + 1;
    }

    private void drawWorkSummary(GuiGraphicsExtractor graphics, TradeSnapshotPayload.Offer offer) {
        int panelX = leftPos + 179;
        int panelY = topPos + 22;
        Component stock = Component.translatable("gui.totem_villagers.trade.stock",
                offer.availableStock(), offer.requiredStock());
        panelY = paragraph(graphics, stock, panelX, panelY, stockColour(offer));

        Component activity = offer.totalWorkTicks() > 0
                ? Component.translatable("gui.totem_villagers.trade.work", source(offer.source()),
                        offer.progressTicks(), offer.totalWorkTicks())
                : Component.translatable("gui.totem_villagers.trade.work.unmapped");
        panelY = paragraph(graphics, activity, panelX, panelY, 0xFFE0E0E0);

        Component status = offer.blockedReason().isBlank()
                ? Component.translatable("gui.totem_villagers.trade.ready")
                : Component.translatable("gui.totem_villagers.trade.blocked", blockedReason(offer.blockedReason()));
        panelY = paragraph(graphics, status, panelX, panelY,
                offer.blockedReason().isBlank() ? 0xFF8CFF8C : 0xFFFFA0A0);

        if (!offer.recipeInputs().isEmpty()) {
            Component ingredients = Component.translatable("gui.totem_villagers.trade.ingredients",
                    offer.recipeInputs().stream()
                            .map(input -> shortItemName(input.itemId()) + " ×" + input.count())
                            .collect(Collectors.joining(", ")));
            graphics.text(font, trim(ingredients, PANEL_WIDTH), panelX, panelY, 0xFFE0E0E0);
        }
    }

    private Component source(String id) {
        return id == null || id.isBlank()
                ? Component.translatable("gui.totem_villagers.trade.source.unknown")
                : Component.translatable("gui.totem_villagers.trade.source." + id);
    }

    private Component blockedReason(String code) {
        return Component.translatable("gui.totem_villagers.trade.reason." + code);
    }

    private Component trim(Component text, int maximumWidth) {
        return Component.literal(font.plainSubstrByWidth(text.getString(), maximumWidth));
    }

    private static int stockColour(TradeSnapshotPayload.Offer offer) {
        return offer.availableStock() >= offer.requiredStock() ? 0xFF8CFF8C : 0xFFFFD080;
    }

    private void drawPersonalInventory(GuiGraphicsExtractor graphics, TradeSnapshotPayload snapshot, int mouseX, int mouseY) {
        int panelX = leftPos + 8;
        int panelY = topPos + 21;
        graphics.text(font, Component.translatable("gui.totem_villagers.work_inventory.title"), panelX, panelY, 0xFFE0E0E0);

        Map<Integer, TradeSnapshotPayload.WorkInventorySlot> slots = snapshot.workInventory().stream()
                .collect(Collectors.toMap(TradeSnapshotPayload.WorkInventorySlot::index, slot -> slot));
        TradeSnapshotPayload.WorkInventorySlot hovered = null;
        for (int index = 0; index < 27; index++) {
            int slotX = panelX + (index % 9) * SLOT_SIZE;
            int slotY = panelY + 12 + (index / 9) * SLOT_SIZE;
            TradeSnapshotPayload.WorkInventorySlot slot = slots.get(index);
            graphics.fill(slotX, slotY, slotX + 17, slotY + 17, slot == null ? 0xFF2C333A : 0xFF526A46);
            graphics.fill(slotX + 1, slotY + 1, slotX + 16, slotY + 16, slot == null ? 0xFF172027 : 0xFF263A22);
            if (slot != null) {
                ItemStack visualStack = visualStack(slot);
                graphics.item(visualStack, slotX + 1, slotY + 1);
                graphics.itemDecorations(font, visualStack, slotX + 1, slotY + 1);
                if (mouseX >= slotX && mouseX < slotX + 17 && mouseY >= slotY && mouseY < slotY + 17) {
                    hovered = slot;
                }
            }
        }

        Component reserved = snapshot.reservedMaterials().isEmpty()
                ? Component.translatable("gui.totem_villagers.work_inventory.reserved.none")
                : Component.translatable("gui.totem_villagers.work_inventory.reserved",
                        snapshot.reservedMaterials().stream()
                                .map(material -> shortItemName(material.itemId()) + " ×" + material.count())
                                .collect(Collectors.joining(", ")));
        graphics.text(font, trim(reserved, INVENTORY_PANEL_WIDTH - 3), panelX, panelY + 68, 0xFFFFD080);
        Component home = snapshot.home().map(bed -> Component.translatable("gui.totem_villagers.home",
                bed.pos().getX(), bed.pos().getY(), bed.pos().getZ())).orElseGet(() ->
                Component.translatable("gui.totem_villagers.home.none"));
        graphics.text(font, trim(home, INVENTORY_PANEL_WIDTH - 3), panelX, panelY + 79, 0xFFE0E0E0);
        if (mouseX >= panelX && mouseX < panelX + INVENTORY_PANEL_WIDTH && mouseY >= panelY + 79 && mouseY < panelY + 89)
            snapshot.home().ifPresent(bed -> graphics.setTooltipForNextFrame(font,
                    home.copy().append(" (" + bed.dimension().identifier() + ")"), mouseX, mouseY));
        int nextLine = panelY + 90;
        if (snapshot.workZone().isPresent()) {
            drawWorkZoneStatus(graphics, snapshot.workZone().orElseThrow(), panelX, nextLine);
            nextLine += 20;
        }
        if (snapshot.guardPost().isPresent()) {
            drawGuardPostStatus(graphics, snapshot.guardPost().orElseThrow(), panelX, nextLine);
        }
        if (hovered != null) {
            Component detail = Component.translatable("gui.totem_villagers.work_inventory.slot", hovered.itemId(), hovered.count());
            graphics.setTooltipForNextFrame(font, detail, mouseX, mouseY);
        }
    }

    private void drawWorkZoneStatus(GuiGraphicsExtractor graphics, TradeSnapshotPayload.WorkZoneStatus status, int panelX, int panelY) {
        Component state = Component.translatable("gui.totem_villagers.work_zone.status." + status.state());
        Component summary = Component.translatable("gui.totem_villagers.work_zone.title", shortRoleName(status.roleId()), state);
        int colour = "inside".equals(status.state()) ? 0xFF8CFF8C : 0xFFFFD080;
        graphics.text(font, trim(summary, INVENTORY_PANEL_WIDTH - 3), panelX, panelY, colour);
        status.boundary().ifPresent(boundary -> {
            Component bounds = Component.translatable("gui.totem_villagers.work_zone.bounds", boundary.dimensionId(),
                    boundary.minimumX(), boundary.minimumY(), boundary.minimumZ(),
                    boundary.maximumX(), boundary.maximumY(), boundary.maximumZ());
            graphics.text(font, trim(bounds, INVENTORY_PANEL_WIDTH - 3), panelX, panelY + 10, 0xFFE0E0E0);
        });
    }

    private void drawGuardPostStatus(GuiGraphicsExtractor graphics, TradeSnapshotPayload.GuardPostStatus status,
                                     int panelX, int panelY) {
        Component state = Component.translatable("gui.totem_villagers.guard_post.status." + status.state());
        int colour = "defended".equals(status.state()) ? 0xFF8CFF8C
                : "constructing".equals(status.state()) ? 0xFFFFD080 : 0xFFFFA0A0;
        graphics.text(font, trim(Component.translatable("gui.totem_villagers.guard_post.title", state),
                INVENTORY_PANEL_WIDTH - 3), panelX, panelY, colour);
        Component demand = Component.translatable("gui.totem_villagers.guard_post.demand", status.managedGolems(),
                status.defenceDemand(), status.nearbyThreats());
        graphics.text(font, trim(demand, INVENTORY_PANEL_WIDTH - 3), panelX, panelY + 10, 0xFFE0E0E0);
        status.post().ifPresent(post -> {
            Component location = Component.translatable("gui.totem_villagers.guard_post.location", post.dimensionId(),
                    post.padX(), post.padY(), post.padZ());
            graphics.text(font, trim(location, INVENTORY_PANEL_WIDTH - 3), panelX, panelY + 20, 0xFFE0E0E0);
        });
        status.construction().ifPresent(progress -> {
            Component construction = progress.totalSteps() == 0
                    ? Component.translatable("gui.totem_villagers.guard_post.construction.unknown", progress.orderId(),
                    progress.placedSteps())
                    : Component.translatable("gui.totem_villagers.guard_post.construction", progress.orderId(),
                    progress.placedSteps(), progress.totalSteps());
            graphics.text(font, trim(construction, INVENTORY_PANEL_WIDTH - 3), panelX, panelY + 30, 0xFFFFD080);
        });
    }

    private static String shortItemName(String itemId) {
        int namespace = itemId.indexOf(':');
        String path = namespace >= 0 ? itemId.substring(namespace + 1) : itemId;
        return path.replace('_', ' ');
    }

    private static String shortRoleName(String roleId) {
        int namespace = roleId.indexOf(':');
        String path = namespace >= 0 ? roleId.substring(namespace + 1) : roleId;
        return path.replace('_', ' ');
    }

    private static ItemStack visualStack(TradeSnapshotPayload.WorkInventorySlot slot) {
        Identifier id = Identifier.tryParse(slot.itemId());
        Item item = id == null ? null : BuiltInRegistries.ITEM.getValue(id);
        return item == null ? ItemStack.EMPTY : new ItemStack(item, slot.count());
    }
}
