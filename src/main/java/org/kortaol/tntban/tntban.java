package org.kortaol.tntban;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.UserBanListEntry;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;

import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

// The value here should match an entry in the META-INF/mods.toml file
@Mod(tntban.MODID)
public class tntban {

    // Define mod id in a common place for everything to reference
    public static final String MODID = "tntban";
    // Directly reference a slf4j logger
    private static final Logger LOGGER = LogUtils.getLogger();

    public tntban() {
        //noinspection removal
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        // Register the commonSetup method for modloading
        modEventBus.addListener(this::commonSetup);

        // Register ourselves for server and other game events we are interested in
        MinecraftForge.EVENT_BUS.register(this);

        modEventBus.addListener(Config::onLoad);
        if (Config.bed_ban) {
            modEventBus.addListener(this::onBedPlaced);
        }
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        // Some common setup code
        LOGGER.info("TNT ban active");
        //noinspection removal
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, Config.SPEC);
    }

    @SubscribeEvent
    public void onTntInHand(TickEvent.PlayerTickEvent event) {
        if (Config.restricted_players.contains("everyone") || Config.restricted_players.contains(event.player.getDisplayName().getString())) {
//            }
            if (!Config.ban_players) {
                if (Config.items.contains(event.player.getItemInHand(InteractionHand.MAIN_HAND).getItem())) {
                    event.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.POPPY, event.player.getItemInHand(InteractionHand.MAIN_HAND).getCount()));
                }
                else if (Config.items.contains(event.player.getItemInHand(InteractionHand.OFF_HAND).getItem())) {
                    event.player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.POPPY, event.player.getItemInHand(InteractionHand.OFF_HAND).getCount()));
                }
            }
            else {
                if (Config.items.contains(event.player.getItemInHand(InteractionHand.MAIN_HAND).getItem()) ||
                        Config.items.contains(event.player.getItemInHand(InteractionHand.OFF_HAND).getItem())) {
                    event.player.getServer().getPlayerList().getBans().add(new UserBanListEntry(event.player.getGameProfile(),
                        null, event.player.getName().getString(), new Date(), "Использование запрещённого предмета")
                    );
                    ((ServerPlayer) event.player).connection.disconnect(null);
                }
            }
        }
    }

    @SubscribeEvent
    public void onBedPlaced(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (playerRestricted(player)) {
            if ((player.level().dimension().equals(ServerLevel.NETHER) && event.getPlacedBlock().getTags().anyMatch(blockTagKey -> blockTagKey.equals(BlockTags.BEDS))) ||
                (player.level().dimension().equals(ServerLevel.OVERWORLD) && player.getItemInHand(InteractionHand.MAIN_HAND).is(Items.RESPAWN_ANCHOR))) {
                event.setCanceled(true);
            }
        }
    }

    private boolean playerRestricted (Player player) { return Config.restricted_players.contains("everyone") || Config.restricted_players.contains(player.getDisplayName().getString()); }

    private static class Config {

        public static Set<Item> items = Set.of();
        public static boolean bed_ban;
        public static Set<String> restricted_players = Set.of();
        public static boolean ban_players;

        private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();
        private static final ForgeConfigSpec.ConfigValue<List<? extends String>> ITEMS_LIST = BUILDER
                .comment("Список запрещёнки")
                .defineListAllowEmpty("items", List.of("minecraft:tnt", "minecraft:tnt_minecart", "minecraft:end_crystal", "minecraft:wither_skeleton_skull"), Config::validateItemName);
        private static final ForgeConfigSpec.BooleanValue BED_BAN = BUILDER
                .comment("Блокировать кровати и якори в неверных измерениях")
                .define("bed_ban", true);
        private static final ForgeConfigSpec.ConfigValue<List<? extends String>> RESTRICTED_PLAYERS = BUILDER
                .comment("Список никнеймов, на которые распространяется запрет (\"everyone\" распространяет запрет на всех)")
                .defineListAllowEmpty("restricted_players", List.of(), (Object obj) -> obj instanceof String );
        private static final ForgeConfigSpec.BooleanValue BAN_PLAYERS = BUILDER
                .comment("Банить или превращать запрещёнку в цветочки")
                .define("ban_players", false);

        static final ForgeConfigSpec SPEC = BUILDER.build();

        private static boolean validateItemName(final Object obj) {
            //noinspection removal
            return obj instanceof final String itemName && ForgeRegistries.ITEMS.containsKey(new ResourceLocation(itemName));
        }

        static void onLoad(final ModConfigEvent event)
        {
            bed_ban = BED_BAN.get();
            ban_players = BAN_PLAYERS.get();
            restricted_players = RESTRICTED_PLAYERS.get().stream()
                    .map(String::toString)
                    .collect(Collectors.toSet());

            // convert the list of strings into a set of items
            //noinspection removal
            items = ITEMS_LIST.get().stream()
                    .map(itemName -> ForgeRegistries.ITEMS.getValue(new ResourceLocation(itemName)))
                    .collect(Collectors.toSet());
        }
    }
}
