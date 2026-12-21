package com.ancientarcana.mixin;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.util.AncientSpellHelper;
import io.redspace.ironsspellbooks.api.spells.ISpellContainer;
import io.redspace.ironsspellbooks.api.spells.SpellData;
import io.redspace.ironsspellbooks.render.ScrollModel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@Mixin(value = ScrollModel.class, remap = false)
public class ScrollModelMixin {
    private static final ResourceLocation FUSED_SCROLL_MODEL = AncientArcana.id("item/scroll_fused");
    private static final ResourceLocation CONTRACT_SCROLL_MODEL = AncientArcana.id("item/scroll_contract_summon");

    @Inject(method = "getModelFromTag", at = @At("HEAD"), cancellable = true)
    private void ancientArcana$useCustomScrollModels(
            ItemStack itemStack,
            CompoundTag tag,
            CallbackInfoReturnable<Optional<ResourceLocation>> cir) {
        if (itemStack == null || itemStack.isEmpty() || !ISpellContainer.isSpellContainer(itemStack)) {
            return;
        }
        SpellData spellData = ISpellContainer.get(itemStack).getSpellAtIndex(0);
        if (spellData == null || spellData == SpellData.EMPTY) {
            return;
        }
        if (AncientSpellHelper.isFusedSpell(spellData.getSpell())) {
            cir.setReturnValue(Optional.of(FUSED_SCROLL_MODEL));
        } else if (AncientSpellHelper.isContractSummonSpell(spellData.getSpell())) {
            cir.setReturnValue(Optional.of(CONTRACT_SCROLL_MODEL));
        }
    }
}
