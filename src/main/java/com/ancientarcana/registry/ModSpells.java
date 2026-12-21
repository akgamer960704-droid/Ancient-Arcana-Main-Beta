package com.ancientarcana.registry;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.spell.AegisSealSpell;
import com.ancientarcana.spell.AncientForgemasterSpell;
import com.ancientarcana.spell.AnotherWorldSpell;
import com.ancientarcana.spell.DisintegrationSpell;
import com.ancientarcana.spell.DivineJudgementSpell;
import com.ancientarcana.spell.SovereignContractSpell;
import com.ancientarcana.spell.VeilbreakerSpell;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public class ModSpells {
    public static final DeferredRegister<AbstractSpell> SPELLS =
            DeferredRegister.create(SpellRegistry.SPELL_REGISTRY_KEY, AncientArcana.MOD_ID);

    // Ancient Grimoire Mythic Spells
    public static final RegistryObject<AbstractSpell> DISINTEGRATION =
            SPELLS.register("disintegration", DisintegrationSpell::new);

    public static final RegistryObject<AbstractSpell> VEILBREAKER =
            SPELLS.register("veilbreaker", VeilbreakerSpell::new);

    public static final RegistryObject<AbstractSpell> AEGIS_SEAL =
            SPELLS.register("aegis_seal", AegisSealSpell::new);

    public static final RegistryObject<AbstractSpell> SOVEREIGN_CONTRACT =
            SPELLS.register("sovereign_contract", SovereignContractSpell::new);

    // Cursed Ancient Grimoire Mythic Spells
    public static final RegistryObject<AbstractSpell> DIVINE_JUDGEMENT =
            SPELLS.register("divine_judgement", DivineJudgementSpell::new);

    public static final RegistryObject<AbstractSpell> ANOTHER_WORLD =
            SPELLS.register("another_world", AnotherWorldSpell::new);

    public static final RegistryObject<AbstractSpell> ANCIENT_FORGEMASTER =
            SPELLS.register("ancient_forgemaster", AncientForgemasterSpell::new);

    public static void register(IEventBus eventBus) {
        SPELLS.register(eventBus);
    }
}
