package org.embeddedt.archaicfix.mixins.client.core;

import com.google.common.collect.ImmutableList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainerCreative;
import net.minecraft.client.renderer.InventoryEffectRenderer;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import org.embeddedt.archaicfix.ArchaicFix;
import org.embeddedt.archaicfix.ArchaicLogger;
import org.embeddedt.archaicfix.config.ArchaicConfig;
import org.embeddedt.archaicfix.helpers.NEISearchHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.Future;
import java.util.function.Function;
import java.util.stream.Collectors;

@Mixin(GuiContainerCreative.class)
public abstract class MixinGuiContainerCreative extends InventoryEffectRenderer {
    private static List<ItemStack> initialCreativeItems = null;
    private static final ForkJoinPool creativeSearchPool = new ForkJoinPool();

    @Shadow private static int selectedTabIndex;

    @Shadow private GuiTextField searchField;

    @Shadow private float currentScroll;

    private int debounceTicks = 0;
    private boolean needSearchUpdate = false;
    private boolean firstSearch = true;
    /**
     * Filtering running on {@link #creativeSearchPool}. It is polled every tick so the render thread never blocks on it.
     */
    private Future<List<ItemStack>> pendingSearch = null;
    private String pendingSearchText = null;

    public MixinGuiContainerCreative(Container p_i1089_1_) {
        super(p_i1089_1_);
    }

    @Inject(method = "updateCreativeSearch", at = @At(value = "HEAD"), cancellable = true)
    private void asyncSearch(CallbackInfo ci) {
        if(ArchaicConfig.asyncCreativeSearch) {
            ci.cancel();
            needSearchUpdate = true;
            if(firstSearch) {
                debounceTicks = 0;
                firstSearch = false;
            } else
                debounceTicks = 5;
        }
    }

    @Inject(method = "updateScreen", at = @At(value = "TAIL"))
    private void performRealSearch(CallbackInfo ci) {
        if(!ArchaicConfig.asyncCreativeSearch)
            return;

        // Apply a finished background search. Results for an outdated query are discarded and searched again.
        if(pendingSearch != null && pendingSearch.isDone()) {
            List<ItemStack> result = takePendingResult();
            if(pendingSearchText != null && pendingSearchText.equals(currentSearchText())) {
                applyItems(result);
            } else {
                needSearchUpdate = true;
            }
        }

        if(!needSearchUpdate)
            return;

        String search = currentSearchText();
        if(search.length() == 0)
            debounceTicks = 0;
        debounceTicks--;
        if(debounceTicks > 0)
            return;
        // A previous query is still being filtered; wait for it to finish before starting another one.
        if(pendingSearch != null)
            return;

        needSearchUpdate = false;
        GuiContainerCreative.ContainerCreative containercreative = (GuiContainerCreative.ContainerCreative)this.inventorySlots;
        CreativeTabs tab = CreativeTabs.creativeTabArray[selectedTabIndex];
        if (tab.hasSearchBar() && tab != CreativeTabs.tabAllSearch) {
            tab.displayAllReleventItems(containercreative.itemList);
        } else {
            ensureInitialCreativeItems();
            if(search.length() > 0) {
                // Capture everything that touches the Minecraft singleton on this (the main) thread.
                Function<ItemStack, String> nameSupplier = ArchaicFix.NEI_INSTALLED ? new NEISearchHelper() : vanillaNameSupplier();
                final List<ItemStack> source = initialCreativeItems;
                pendingSearchText = search;
                pendingSearch = creativeSearchPool.submit(() ->
                        source.parallelStream()
                                .filter(stack -> {
                                    String s = nameSupplier.apply(stack);
                                    if(s != null)
                                        return s.contains(search);
                                    else
                                        return false;
                                })
                                .collect(Collectors.toList())
                );
            } else {
                applyItems(initialCreativeItems);
            }
        }
    }

    private String currentSearchText() {
        return this.searchField.getText().toLowerCase();
    }

    private List<ItemStack> takePendingResult() {
        Future<List<ItemStack>> finished = pendingSearch;
        pendingSearch = null;
        try {
            return finished.get();
        } catch (ExecutionException e) {
            ArchaicLogger.LOGGER.error("Failed to build filtered creative item list", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            ArchaicLogger.LOGGER.error("Interrupted while building filtered creative item list", e);
        } catch (CancellationException ignored) {
            // Cancelled on purpose, nothing to show.
        }
        return ImmutableList.of();
    }

    private void applyItems(List<ItemStack> items) {
        GuiContainerCreative.ContainerCreative containercreative = (GuiContainerCreative.ContainerCreative)this.inventorySlots;
        containercreative.itemList.clear();
        containercreative.itemList.addAll(items);
        containercreative.scrollTo(0.0F);
        this.currentScroll = 0.0F;
    }

    private static void ensureInitialCreativeItems() {
        if(initialCreativeItems != null)
            return;
        List<ItemStack> items = new ArrayList<>();
        for (Object o : Item.itemRegistry) {
            Item item = (Item) o;

            if (item != null && item.getCreativeTab() != null) {
                try {
                    // Use the item's own tab, as the creative GUI does when it fills a tab.
                    item.getSubItems(item, item.getCreativeTab(), items);
                } catch(Exception e) {
                    ArchaicLogger.LOGGER.error("Item " + item + " threw an error while populating the creative item list!", e);
                }
            }
        }
        for(Enchantment enchantment : Enchantment.enchantmentsList) {
            if (enchantment != null && enchantment.type != null)
            {
                try {
                    Items.enchanted_book.func_92113_a(enchantment, items);
                } catch(Exception e) {
                    ArchaicLogger.LOGGER.error("Enchantment " + enchantment + " threw an error while populating the creative item list!", e);
                }
            }
        }
        initialCreativeItems = items;
    }

    /**
     * Name supplier for the vanilla search. The player and tooltip setting are read here, on the main thread,
     * because the returned function runs on the search pool.
     */
    private static Function<ItemStack, String> vanillaNameSupplier() {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.thePlayer;
        boolean advancedTooltips = mc.gameSettings.advancedItemTooltips;
        return stack -> String.join("", stack.getTooltip(player, advancedTooltips)).toLowerCase();
    }
}
