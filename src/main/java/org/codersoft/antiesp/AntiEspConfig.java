package org.codersoft.antiesp;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class AntiEspConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("antiesp.json");

	private static final List<String> DEFAULT_PREFIXES = List.of(
			"Alex", "Aiden", "Ari", "Ash", "Ben", "Blake", "Cal", "Cam", "Casey", "Chris",
			"Cody", "Dan", "Dev", "Drew", "Eli", "Ember", "Evan", "Finn", "Gray", "Haru",
			"Hayden", "Ian", "Ivy", "Jace", "Jade", "Jake", "Jay", "Jesse", "Kai", "Kane",
			"Kira", "Leo", "Liam", "Luca", "Mason", "Max", "Mia", "Milo", "Nate", "Nico",
			"Noah", "Nora", "Oli", "Owen", "Quinn", "Reese", "Remy", "Robin", "Ryan", "Sam",
			"Sage", "Sky", "Sora", "Theo", "Toby", "Tyler", "Vale", "Vik", "Will", "Zane"
	);
	private static final List<String> DEFAULT_SUFFIXES = List.of(
			"", "_", "x", "XD", "_YT", "_MC", "Plays", "Gaming", "Craft", "PvP", "Boi", "Kid",
			"Man", "Wolf", "Fox", "Cat", "Bee", "Oak", "Stone", "Moon", "Star", "Rain", "Fire",
			"Frost", "Storm", "Byte", "Clutch", "Sniper", "Vibe", "Zen", "404", "77", "21", "99"
	);
	private static final List<String> DEFAULT_MOB_TYPES = List.of(
			"minecraft:zombie", "minecraft:skeleton", "minecraft:creeper", "minecraft:zombie_villager",
			"minecraft:drowned", "minecraft:witch", "minecraft:pillager", "minecraft:vindicator",
			"minecraft:blaze", "minecraft:slime", "minecraft:silverfish", "minecraft:zombified_piglin",
			"minecraft:piglin", "minecraft:hoglin", "minecraft:cow", "minecraft:pig",
			"minecraft:sheep", "minecraft:chicken", "minecraft:wolf", "minecraft:cat",
			"minecraft:horse", "minecraft:villager", "minecraft:goat", "minecraft:fox",
			"minecraft:rabbit"
	);
	// Previous default list; migrated automatically on load because spider/enderman
	// render eye layers even while invisible and reveal the decoy to normal clients.
	private static final List<String> LEGACY_DEFAULT_MOB_TYPES = List.of(
			"minecraft:zombie", "minecraft:skeleton", "minecraft:creeper", "minecraft:spider",
			"minecraft:enderman", "minecraft:zombie_villager", "minecraft:drowned", "minecraft:witch",
			"minecraft:pillager", "minecraft:vindicator", "minecraft:blaze", "minecraft:slime",
			"minecraft:silverfish", "minecraft:zombified_piglin", "minecraft:piglin", "minecraft:hoglin",
			"minecraft:cow", "minecraft:pig", "minecraft:sheep", "minecraft:chicken", "minecraft:wolf",
			"minecraft:cat", "minecraft:horse"
	);
	private static final List<String> DEFAULT_ITEM_TYPES = List.of(
			"minecraft:diamond", "minecraft:emerald", "minecraft:gold_ingot", "minecraft:iron_ingot",
			"minecraft:ancient_debris", "minecraft:netherite_scrap", "minecraft:enchanted_golden_apple",
			"minecraft:ender_pearl", "minecraft:diamond_sword", "minecraft:diamond_pickaxe",
			"minecraft:totem_of_undying", "minecraft:elytra", "minecraft:shulker_shell", "minecraft:nether_star"
	);
	private static final List<String> DEFAULT_BLOCK_TYPES = List.of(
			"minecraft:coal_ore", "minecraft:iron_ore", "minecraft:copper_ore", "minecraft:gold_ore",
			"minecraft:redstone_ore", "minecraft:lapis_ore", "minecraft:diamond_ore", "minecraft:emerald_ore",
			"minecraft:deepslate_coal_ore", "minecraft:deepslate_iron_ore", "minecraft:deepslate_copper_ore",
			"minecraft:deepslate_gold_ore", "minecraft:deepslate_redstone_ore", "minecraft:deepslate_lapis_ore",
			"minecraft:deepslate_diamond_ore", "minecraft:deepslate_emerald_ore", "minecraft:ancient_debris",
			"minecraft:nether_gold_ore", "minecraft:nether_quartz_ore"
	);
	private static final List<String> DEFAULT_STORAGE_TYPES = List.of(
			"minecraft:chest", "minecraft:barrel", "minecraft:furnace", "minecraft:blast_furnace",
			"minecraft:smoker", "minecraft:hopper", "minecraft:dispenser", "minecraft:dropper",
			"minecraft:brewing_stand", "minecraft:ender_chest", "minecraft:shulker_box",
			"minecraft:trapped_chest"
	);
	private static final List<String> DEFAULT_HIDDEN_STORAGE_TYPES = List.of(
			"minecraft:chest", "minecraft:trapped_chest",
			"minecraft:copper_chest", "minecraft:exposed_copper_chest",
			"minecraft:weathered_copper_chest", "minecraft:oxidized_copper_chest",
			"minecraft:waxed_copper_chest", "minecraft:waxed_exposed_copper_chest",
			"minecraft:waxed_weathered_copper_chest", "minecraft:waxed_oxidized_copper_chest",
			"minecraft:barrel", "minecraft:furnace", "minecraft:blast_furnace", "minecraft:smoker",
			"minecraft:hopper", "minecraft:dispenser", "minecraft:dropper",
			"minecraft:brewing_stand", "minecraft:ender_chest",
			"minecraft:chiseled_bookshelf", "minecraft:crafter", "minecraft:decorated_pot",
			"minecraft:shulker_box", "minecraft:white_shulker_box", "minecraft:orange_shulker_box",
			"minecraft:magenta_shulker_box", "minecraft:light_blue_shulker_box",
			"minecraft:yellow_shulker_box", "minecraft:lime_shulker_box", "minecraft:pink_shulker_box",
			"minecraft:gray_shulker_box", "minecraft:light_gray_shulker_box",
			"minecraft:cyan_shulker_box", "minecraft:purple_shulker_box", "minecraft:blue_shulker_box",
			"minecraft:brown_shulker_box", "minecraft:green_shulker_box", "minecraft:red_shulker_box",
			"minecraft:black_shulker_box",
			"minecraft:acacia_shelf", "minecraft:bamboo_shelf", "minecraft:birch_shelf",
			"minecraft:cherry_shelf", "minecraft:crimson_shelf", "minecraft:dark_oak_shelf",
			"minecraft:jungle_shelf", "minecraft:mangrove_shelf", "minecraft:oak_shelf",
			"minecraft:pale_oak_shelf", "minecraft:poplar_shelf", "minecraft:spruce_shelf",
			"minecraft:warped_shelf"
	);
	private static final List<String> DEFAULT_STORAGE_LOOT = List.of(
			"minecraft:diamond", "minecraft:iron_ingot", "minecraft:gold_ingot", "minecraft:emerald",
			"minecraft:redstone", "minecraft:lapis_lazuli", "minecraft:coal", "minecraft:copper_ingot",
			"minecraft:ancient_debris", "minecraft:netherite_scrap", "minecraft:enchanted_book",
			"minecraft:golden_apple", "minecraft:ender_pearl", "minecraft:arrow"
	);

	// Real signed skin textures (value|signature) from Mojang sessionserver.
	private static final List<String> DEFAULT_SKIN_TEXTURES = List.of(
			"ewogICJ0aW1lc3RhbXAiIDogMTc5ODQzNDgxOTIyNiwKICAicHJvZmlsZUlkIiA6ICIwNjlhNzlmNDQ0ZTk0NzI2YTViZWZjYTkwZTM4YWFmNSIsCiAgInBy" + "b2ZpbGVOYW1lIiA6ICJOb3RjaCIsCiAgInNpZ25hdHVyZVJlcXVpcmVkIiA6IHRydWUsCiAgInRleHR1cmVzIiA6IHsKICAgICJTS0lOIiA6IHsKICAgICAg" + "InVybCIgOiAiaHR0cDovL3RleHR1cmVzLm1pbmVjcmFmdC5uZXQvdGV4dHVyZS8yOTIwMDlhNDkyNWI1OGYwMmM3N2RhZGMzZWNlZjA3ZWE0Yzc0NzJmNjRl" + "MGZkYzMyY2U1NTIyNDg5MzYyNjgwIgogICAgfQogIH0KfQ==|BDeLvwT1OmHq+c/txwll9NBnsiQYNhA4oE0vkPgiF10hF7OOSP9P+tegBxtcIhuAHd5rTZk" + "gLFs9lOG5epn8qXPWYkqxvnOthavjZO/vS18Tt+kxLJy7gM1lzapSECQU63qxtsiMoRQ5kxYTsclj/KCdyP9hw1Ud6/DyyNRNGW9FPLPdgIxroYvOoE0I+Xs" + "qvXhhVxVspshOUsdeHXWhj1DGNu+c3IfSBfuOCN9L0pKYgttDhAzWeJbo9Kd6Cdb3VumYnfubT9gVTTTUSiw9f5ZQX8dyiownfU4SVMMiVLZLucXZVh14TMv" + "Pm98QXNEgmpU5CuK4JoN8QVS3gIPD2X4h36DGcHw2LJJHpwB+r2JzbPHuVhigkCQqeltoBx4Z6R9hOKEIaZMFhvHzLjnDMcwC4/oDCzUy8usez3n41bQjzjC" + "BH/9R9JVTMyuijF01rF2EwRSxmdZh2KSRssD9B+BDcfpmUoKTYSy4eLGMWqmcq90aXynUPnyqTO+uwSczjMvjj9rAsWk+LS98oMJaTWHpGZvXifhWXPFnYLD" + "h+6olVZ7EWKzWdCxdUyyDk87oTvQT/ziX7y5449tPMbg/juXLnv3vLBNal60FLyDMO17AZ4h08wKULqQyKAdEX9dmpXlJME/heFw+6o2u/gO3nbHqzXlnU0A" + "EqEjZQUAiuP8=",
			"ewogICJ0aW1lc3RhbXAiIDogMTc5ODQzNDgyMTkzNywKICAicHJvZmlsZUlkIiA6ICI4NTNjODBlZjNjMzc0OWZkYWE0OTkzOGI2NzRhZGFlNiIsCiAgInBy" + "b2ZpbGVOYW1lIiA6ICJqZWJfIiwKICAic2lnbmF0dXJlUmVxdWlyZWQiIDogdHJ1ZSwKICAidGV4dHVyZXMiIDogewogICAgIlNLSU4iIDogewogICAgICAi" + "dXJsIiA6ICJodHRwOi8vdGV4dHVyZXMubWluZWNyYWZ0Lm5ldC90ZXh0dXJlLzdmZDliYTQyYTdjODFlZWVhMjJmMTUyNDI3MWFlODVhOGUwNDVjZTBhZjVh" + "NmFlMTZjNjQwNmFlOTE3ZTY4YjUiCiAgICB9LAogICAgIkNBUEUiIDogewogICAgICAidXJsIiA6ICJodHRwOi8vdGV4dHVyZXMubWluZWNyYWZ0Lm5ldC90" + "ZXh0dXJlLzllNTA3YWZjNTYzNTk5NzhhM2ViM2UzMjM2NzA0MmI4NTNjZGRkMDk5NWQxN2QwZGE5OTU2NjI5MTNmYjAwZjciCiAgICB9CiAgfQp9|HUPobyK" + "FVbRIXfruPlTXSpacW3oyM0zGVkXvl3A7nysZHXh0k/wc8BnyxyP3Q1RtysLBWnw0Ogf5OvA0jIR0KmElgB20/1kSWOQyRu9ibaklO4uq1MCW9FdczOWmHNr" + "CedKui/5iJxYFoD9ceN7VMePj+ZAHx7H/A8GoZqvTV1yOCm3qiBKlOhUjbE7MgO8Gl2daL629ZsQtE6oYxp4BmBzknFSuCPTetuvU+aSv54niOPDTZ6XGPoi" + "dr3LPDUS3HrSt2x5SM6dtXDV4AYxJ18BRuzIwpmVPULH8JOt0j3IMYtEmuNABN+4wmsrcq3JFD28XD05pPNHbYg8qJPCI2Da7ZKrSA5JpqlPdq1bS+tSPbbu" + "gBqLE87BqK4+doYSvxC6nYj0ILzTMRUJIgtlF/mRUAUl+FdNRQyx2OrFn96TpXN/RUdle45RDgTZkDNbWRDc8X0kpDchVpKIcsTvjfuUGxGdJa5cTwJDHuUN" + "zgKNxs9iM71MPWhquJ2WcMgoRbtqHR5XD3lgdDrXU7KNfjZBEz3naB9McKMjnr1PL30cBMN425uivek9F4L/dNcsMc7sj5c8Z7j4+BLdr4Pq9D7GfjntElb7" + "Milbn9fXtNNY/erdlld9tMvXEwG7P4M1H+ajQyBscRVcxn3wKZ1/BGpK14bt2U5kPs5EZ9QCxGiU=",
			"ewogICJ0aW1lc3RhbXAiIDogMTc5ODQzNDgyNDY3NSwKICAicHJvZmlsZUlkIiA6ICI2MTY5OWIyZWQzMjc0YTAxOWYxZTBlYThjM2YwNmJjNiIsCiAgInBy" + "b2ZpbGVOYW1lIiA6ICJEaW5uZXJib25lIiwKICAic2lnbmF0dXJlUmVxdWlyZWQiIDogdHJ1ZSwKICAidGV4dHVyZXMiIDogewogICAgIlNLSU4iIDogewog" + "ICAgICAidXJsIiA6ICJodHRwOi8vdGV4dHVyZXMubWluZWNyYWZ0Lm5ldC90ZXh0dXJlLzUwYzQxMGZhZDhkOWQ4ODI1YWQ1NmIwZTQ0M2UyNzc3YTZiNDZi" + "ZmEyMGRhY2QxZDJmNTVlZGM3MWZiZWIwNmQiCiAgICB9LAogICAgIkNBUEUiIDogewogICAgICAidXJsIiA6ICJodHRwOi8vdGV4dHVyZXMubWluZWNyYWZ0" + "Lm5ldC90ZXh0dXJlLzU3ODZmZTk5YmUzNzdkZmI2ODU4ODU5ZjkyNmM0ZGJjOTk1NzUxZTkxY2VlMzczNDY4YzVmYmY0ODY1ZTcxNTEiCiAgICB9CiAgfQp9" + "|mV/nDaO0CCuW6FbmsUsruvVbl7DGQTqFU9vJEaSXcb31/EwLEB6r/kd0vRn+r8hHab3Zln1Bxi2n3U55XiwUB9Bs0j62tNWt0pbsLR6VX2lCgwdBQpmeGZZ" + "MSlZ38oW1lqsrxjdlmi0mg1A26Vz/CLic+n2aIVsJkJY9YLn/4fDTZAudi8UlG4PZBkGP8a5NmiKIvlQy/JOklacSVcDtWP+5JprED+GG3ikMT7uzz6Sgzy4" + "TRakJZykn6MswaNRApyv6UPaukP1JowpeavvFwbHy59n3tRqSSfDb2Sonlzfvofkw+ERB+MZgtOYByD3f56QfAvdTuOCobx2ItC9qMt1gGgK/3EGash/bsiV" + "aCVWKvTroFZJCcijUDpuEvxsP4H4CPZsyshgTmLAnPCZ9XZGGguTygJfNWoYVmaG5JqQ/dE228UWKuBCKaLU/JnjxugLb1rcuvFCU2tGqboM8JFAQlLA8t4R" + "BiJLAmq4ZGIrxuQcw9kXZR5iHuzSbYTOQBUoprqXsvoj2ZMx9v6g65fT6LHFBxZ6habBVSRj1WZBPVkF7QTJcNdI9xq15rveHCrZPWJROr0BWu7s6vluEdvx" + "uRyOCxSdy3mvm7ubJYet/O/sMkkyMcBuIHhPJipNpCEidfmBuCsMk9tJ8xrgBselJJ3fiJgP3CulEYDwMc/c=",
			"ewogICJ0aW1lc3RhbXAiIDogMTc5ODQzNDgyNzQwNCwKICAicHJvZmlsZUlkIiA6ICJlNmI1YzA4ODA2ODA0NGRmOWUxYjliZjExNzkyMjkxYiIsCiAgInBy" + "b2ZpbGVOYW1lIiA6ICJHcnVtbSIsCiAgInNpZ25hdHVyZVJlcXVpcmVkIiA6IHRydWUsCiAgInRleHR1cmVzIiA6IHsKICAgICJTS0lOIiA6IHsKICAgICAg" + "InVybCIgOiAiaHR0cDovL3RleHR1cmVzLm1pbmVjcmFmdC5uZXQvdGV4dHVyZS9kZTM3NzgzMWM0ZmM4OTI4NmNmZjFlNWJhZWIyNDk1MmI5NDFkZDNlMGQ4" + "ZTRmMDkzN2Y5MjJmYTA4OGFiNzkyIgogICAgfSwKICAgICJDQVBFIiA6IHsKICAgICAgInVybCIgOiAiaHR0cDovL3RleHR1cmVzLm1pbmVjcmFmdC5uZXQv" + "dGV4dHVyZS81Nzg2ZmU5OWJlMzc3ZGZiNjg1ODg1OWY5MjZjNGRiYzk5NTc1MWU5MWNlZTM3MzQ2OGM1ZmJmNDg2NWU3MTUxIgogICAgfQogIH0KfQ==|pzo" + "3q7TVYs5esqC3bBh8HtJv5s90yx1tkLT1t8PbXUWidVRm/JyOqfa+tUJhwO+6dmqUnvZG/PtM+eeviWinaHXu54fdDwVBSbHK7WzAsn7MBy67dBYJISE28NZ" + "twPo1sVW3gmbrmDpUKAp86B7o+YxsQ7o+6WSxE/hORx9Us4glP5oruNDZT9XUTXrFUthW5xPbYWZXpb5KIGHkEbZpt9xPGPVsz9buArRk4F6XYWjmu4LD5w0" + "gnSG+ybtE4PU5RmCYYZiCHk+h3uqz5jeP3h/lCkXe3Q6Z57mUm8rBsXjJdCXK2UZscf8+RO2HJgIiwsqHp8/b2mxdx70P4lnkrkiEtLjFOI/U2aBqFLA/Paz" + "j3HBlorgojJS8KXnzXJWUK5UJAhnwF81aWXEEHXTWeqYh+MoEFV/oQ/S7Y8zHTPrqt8I3R1BGf6QqqmqifBsMRmwwwz8p8geLypRXgc1QVNFEJLNcvUyLEG2" + "6TSC4YQHHedlLGrtp2197I6uNur2Eo1IDbrwmL08R2vqh3RYpUDiJYeguo87Qh2yuWfAf7w/Gz9Pz8Sa0fWnm1DxpX0q7nKn/7CEHJ4KKWAWLnuocNSGSkFc" + "g8ONQ17yx4KDyBSwXTt9+p7rhTAtNRL2zyasUjnjd8O7Ji8UJCttyQJGNH9nujVMxvvby8NtaMFZgZaI=",
			"ewogICJ0aW1lc3RhbXAiIDogMTc5ODQzNDgyOTIxOCwKICAicHJvZmlsZUlkIiA6ICIxYzA5NDVhYTY4NTM0OTI1OTNmMjkyZDNjMTY5M2YyMCIsCiAgInBy" + "b2ZpbGVOYW1lIiA6ICJNYXJjX0lSTCIsCiAgInNpZ25hdHVyZVJlcXVpcmVkIiA6IHRydWUsCiAgInRleHR1cmVzIiA6IHsKICAgICJTS0lOIiA6IHsKICAg" + "ICAgInVybCIgOiAiaHR0cDovL3RleHR1cmVzLm1pbmVjcmFmdC5uZXQvdGV4dHVyZS80MGY4NTk1ZTNlNTExNWRlOWI4NWU3N2I1MGQ0YzBjMTU1ZGU4ZWYx" + "NTZmNGVmNjQ1NDdiNGVmYWQyOWMwMjhjIgogICAgfQogIH0KfQ==|pErb6UYULflA87iQC+5ZLwGDV3pCsyOtLdH5GPIfQjewEwCJZF4IKiZuTwZVyLwllnU" + "lRkuvHvUVzloDnXFbL3ZoS04zaXDVmPXiikWDDc1mIehl9otwxsfN9j6Tot9VULt2XDS8bmfswCtg5VNmiRfnPSj/nV4cVxujsreyqmZEk09JMOwncFsrxRq" + "HPUpp3R1UEP0axfUcLLtQ9skamAYYbKNU4TUHhoZPmbOFJ2jjK770nqxNv+xJSdWpcTE+4rrbF1XxYks8Y/5uYi0zUIOfKEEd1fTl8Jl+ECDHiUaU6GGP2ly" + "8s+wxdcVNT5qY5LP/9S4oxCR7zXT9rRg5xtWS37FCjGY20vCa1ysBRx0m5UjyB5ZqSWDoY1jeSLIqd7SeCdzmLavBp0ffKwCE5uRzRsL407Uko3IwRpxWLcx" + "Qk2RtJPiM+fF8hqSZFCRdUGuQ63Gw+1enSEiHliJhxGKvCdFg5KoA0SOMXY4ojBGbRqSxY1AogA2osIXbtxLuCrzEKc6k5VRATD4jdzvqfuc1WMBq20Abzpa" + "C2YWVnWvkoMsoVtxcfJtx4K7OPol9wIMJGjkBBLBd3PGC6ymLIpABArr2M6E9mPhUugfbc6R7qGCKscW0PhR7LJhBFvAnH3gKbAOkzbXY0Y+zC0bO5u+Tf6i" + "WYgjNzKEx1vEeJ0w=",
			"ewogICJ0aW1lc3RhbXAiIDogMTc5ODQzNDgzMTk1NCwKICAicHJvZmlsZUlkIiA6ICI2OTZhODJjZTQxZjQ0YjUxYWEzMWI4NzA5Yjg2ODZmMCIsCiAgInBy" + "b2ZpbGVOYW1lIiA6ICJTZWFyZ2UiLAogICJzaWduYXR1cmVSZXF1aXJlZCIgOiB0cnVlLAogICJ0ZXh0dXJlcyIgOiB7CiAgICAiU0tJTiIgOiB7CiAgICAg" + "ICJ1cmwiIDogImh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNzFjZjA3OTNhNzcyYjIxNjhjYjczZGFhNGIwYzA4ZWMwYTgxN2FiOTZh" + "YzQyNmE4ZGM1Zjc5M2E5ZWU0NWRkNiIKICAgIH0sCiAgICAiQ0FQRSIgOiB7CiAgICAgICJ1cmwiIDogImh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0" + "L3RleHR1cmUvNTc4NmZlOTliZTM3N2RmYjY4NTg4NTlmOTI2YzRkYmM5OTU3NTFlOTFjZWUzNzM0NjhjNWZiZjQ4NjVlNzE1MSIKICAgIH0KICB9Cn0=|UYh" + "yo9tNc0kuA1i4f4hFF77MPG20j9EIIaXmxUPn6K9ToTjAnDytdkS0cFSCyNgZeBEZ1aubCqsNbi0YqevL39zLnH6uODpDy0mVVSrExOP/1VTO4OSdL/j+xHg" + "xA5p6uES6l4RbgzMy2tytpknBBS1ftYU9qBE3sdRdry5sVYd70fc2sfha52jiWJUxemfVYNw4lMNOsWh5vPvZNxqwn6V44DTST2nkutXHs7iyQPXv1JSTqRv" + "iwAqTsGb0K17EUghkNtUD/UQAqXop/387gCyYEg2SWrkswbnDiLaijAixG6lYuYKd7R30tNa/UdPAXtFKVw8hODXi9N2dPyFU/DSqSfiYTOnAnBHaFbaded9" + "tNLoDB3kSdP1qoZuN3Q+yb9SyFmgFt0PEMhWiTI+HRBVyaAx3gUWhhj/CacmzvtfjJeId6unLYYD+xUNGPLOJP3PxFTL83kGc5oTq/ngtwrkZNdahPtwfpFd" + "yTSpD7o2Ok19YXOTgH6KDpPIz1NN8GOw3eiaDzfWAKIRgZ5zGecQoo6n9TrAVuU9qUnxTBL87Tek3xdY2xCAT5lx0Lo4QLGcJNlOSxhjQ3HJ3bonwczweC2Q" + "TwY31Ot+qBSajTZtUbMjL2NLW0MvCn3v7xsxd/9qLE/emkAa+4ZGxP1Bhyo3KM6oRlKYGDOcOuSrPnTo=",
			"ewogICJ0aW1lc3RhbXAiIDogMTc5ODQzNDgzNDc0NiwKICAicHJvZmlsZUlkIiA6ICI5YzJhYzk1ODVkZTk0NWE4OGNhMTQxMjJlYjRjMGI5ZSIsCiAgInBy" + "b2ZpbGVOYW1lIiA6ICJzbGljZWRsaW1lIiwKICAic2lnbmF0dXJlUmVxdWlyZWQiIDogdHJ1ZSwKICAidGV4dHVyZXMiIDogewogICAgIlNLSU4iIDogewog" + "ICAgICAidXJsIiA6ICJodHRwOi8vdGV4dHVyZXMubWluZWNyYWZ0Lm5ldC90ZXh0dXJlLzJkYzVkOGNhOWJkMTQwMGFhZGEwYTk5NGY5ODIxY2E1ZDczNGUz" + "YWNlMWIwYjczZTk5ZTYyZDUyNTNlYmZjNmYiCiAgICB9LAogICAgIkNBUEUiIDogewogICAgICAidXJsIiA6ICJodHRwOi8vdGV4dHVyZXMubWluZWNyYWZ0" + "Lm5ldC90ZXh0dXJlLzU3ODZmZTk5YmUzNzdkZmI2ODU4ODU5ZjkyNmM0ZGJjOTk1NzUxZTkxY2VlMzczNDY4YzVmYmY0ODY1ZTcxNTEiCiAgICB9CiAgfQp9" + "|Hll39vOfSOCd8XsMS4Wn+3h9ybKAMNeVVYoWpwrjUa1DSOSg200gBkGmFHoaD9igE32w5dqpo9OOeLyqod5hOxJhwFe1sADoQw6iLVOQe8dQ6+CiJzrwHGt" + "jSju2mjLeUfGxhteFkpEU/mkS8MQ7J3WK1EzwGOIc21+kF8VEYhytgiuAvrDhtoG7rGbTFIJYDg4jBSrFHa7Mt9tgiFrS1An/kl5ixvI3GUQDpmT6/zaZ18x" + "3e/dFxOTv7hPOVyWJbzSNJ84NT0BZWk0ptzOok44TQsH5yTWhoLjxuNvjLSELGvQ5sTx6idUamiHhP5ZdUn0bJIFFnPgta1Xkg7FioqGU2n2lRjgjGOj4Xuv" + "n/oObqSPjtc7dESsApUvd3T+Sr8s4StIbnGQVcpBl0LSydJATTdlnS3K2BeBjnVcO3T5/9hlwUSVhKei34Nd0P14XIflwt9yrTCxVNZ2C8wizdC2GPIcZji2" + "u0s1jK8z8hsi6gkG6uJW21CAYSRoyStFzCgo0DWEi5lvsPPerHT+4SPJWdkTcacHnr8eEYZIa5F+u943/3IC/6jFD7l4HPUoouOV5kmdS/ux+d3t3ZmAu+iG" + "jik/5UME4v3M2GBQ87qjefIeLXT4sMNDGy719qBCPqX8szUxCbkIM2AoL5c4Gm0BIuyWiLmRPGjEJCvB4ytk=",
			"ewogICJ0aW1lc3RhbXAiIDogMTc5ODQzNDgzNjk1NSwKICAicHJvZmlsZUlkIiA6ICIwYmVjNTcxMTQzMTY0YThmYjYxYjJhMTE5ZTY1MjA4MiIsCiAgInBy" + "b2ZpbGVOYW1lIiA6ICJNb2phbmciLAogICJzaWduYXR1cmVSZXF1aXJlZCIgOiB0cnVlLAogICJ0ZXh0dXJlcyIgOiB7CiAgICAiU0tJTiIgOiB7CiAgICAg" + "ICJ1cmwiIDogImh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNzg2OGYwZmE4Mzc4Nzc2YWMxNTc1ZTZhY2JkZDI3ODExMGIwZDkxY2Ji" + "OWZmOTUwYjhjYTAxMDQ3NDY1MjEwMyIKICAgIH0KICB9Cn0=|VMTTqr8KkmWxiOXGJ41rOAtJEOYzP80vLzYybSc1ol5euta473ep5HBVUaM2aSLHwxTGZP2" + "zlvVaxxYegdHUaEVCKVH7/2S+ArzFJ96Hs+L10Go7MT1CKwzrAk5ZfN4S/0pI3X9P7wJQmfHwKu7yeOd0YORH3NuhpmdGy9VyFVfpLxAwjvZaC9SwmVysUS3" + "xEF18Ly3Bdebi2eB6d3iqSyfWK1xUQUZNx6G2kbGecgSppBi4uo/qLQ/4R/gStWdSjcTZTiKOoOnbH8uW20bWLiTc15L4PO4sOE5ilu3KJfDvhvekzcvaJQ8" + "eNGtSJJSEQIxV7Tqo+PBHQSIzNu+HEKMPcGgnzLAkD6GXs7wOTZAxI5N40kRLIleflgcbbqcfd73H7zlPlyLmUgIX6TyDA1fFCYRBgfSGgvxAODLoltxBss9" + "T9vBNEzZPMyLNYMH6O2ebbWP+yC/yI5nrPF/o64h64RnDcT/TXJw5cB4p9i8hkkwCzA0AIampoMPhufdDc42he9W0XquMhM/SE+Sm/0HCnv2581ZJF1SeNkT" + "ehscoef5yePFxO18VwF6Ro34+assuo8tPJcZCW+hWoIE13TRIlUbuMbG86aZ0Q0A8rfOsVWCqRvoiErwz8trJlTcDSc7q0AsbiVceug6VwsPF3Zf2HHpV3DJ" + "/scFZtBFniTs=",
			"ewogICJ0aW1lc3RhbXAiIDogMTc5ODQzNDgzOTE2NywKICAicHJvZmlsZUlkIiA6ICI4NjY3YmE3MWI4NWE0MDA0YWY1NDQ1N2E5NzM0ZWVkNyIsCiAgInBy" + "b2ZpbGVOYW1lIiA6ICJTdGV2ZSIsCiAgInNpZ25hdHVyZVJlcXVpcmVkIiA6IHRydWUsCiAgInRleHR1cmVzIiA6IHsKICAgICJTS0lOIiA6IHsKICAgICAg" + "InVybCIgOiAiaHR0cDovL3RleHR1cmVzLm1pbmVjcmFmdC5uZXQvdGV4dHVyZS82MGE1YmQwMTZiM2M5YTFiOTI3MmU0OTI5ZTMwODI3YTY3YmU0ZWJiMjE5" + "MDE3YWRiYmM0YTRkMjJlYmQ1YjEiCiAgICB9LAogICAgIkNBUEUiIDogewogICAgICAidXJsIiA6ICJodHRwOi8vdGV4dHVyZXMubWluZWNyYWZ0Lm5ldC90" + "ZXh0dXJlLzk1M2NhYzhiNzc5ZmU0MTM4M2U2NzVlZTJiODYwNzFhNzE2NThmMjE4MGY1NmZiY2U4YWEzMTVlYTcwZTJlZDYiCiAgICB9CiAgfQp9|eXNHka2" + "M5RubRtSlurTgGdJ8j+In/ZXfkB8kn5f8VQBspfaihhouSgeNifJxUMjxW2IDMiKhQCKaf5Zml6POImNiThWXIPVTqieiw5mHIpT1ySu68ZsizuUb7NCdSH+" + "oNTPTSKrKam9O6NqdQiqx85xrxxwtVwxbDd1+WVbMHGQ62OKUr62+UbRnc8o8NiU6QUtFXawqPzGcW4I5/5ALd/Z5ru7ZGN14ccsD72bqX7ImdsThQgGgnwf" + "pVC6m4j48nsOGalFRsxZvFtGuCDmv4rVDldMH4WNGcl6aX2mhkwc088hB4hRTH0o8aA4Mbil1C8oSCgJOpOpom+X1m6QwvClX2jCys70Xy2ltfd72DerEoNn" + "js++Lrwk1ZkD5SE7ZYU+vm4HdSkRSeATisHDMyx7b3ZKIYdPdFC3lmt8eAuOuFkaYz9X2YtmAwyWquG4H6O5GfRoGHPElDvv2ksXGyR76ogH5jf1+KTaVJzM" + "Nh8IowaFqkO7hfTDQPNCV9QedabuK+9wbN38+1LxRndl3jkcc7BN0IJcq1EIkV4OVxrjykpHMEU0Mz2Yz92M7RnifixfTe6C2FJXaMxqT320+eM6Cg1n4OXa" + "mGv9BI3rFdC1qL+ADhaRL8RFM+I3ZIzWYK2A7QtxkbtQWNad/ZtfemlneoUfzUPvb0Mek5r0OXZc=",
			"ewogICJ0aW1lc3RhbXAiIDogMTc5ODQzNDg0MTU5NiwKICAicHJvZmlsZUlkIiA6ICJlYzU2MTUzOGYzZmQ0NjFkYWZmNTA4NmIyMjE1NGJjZSIsCiAgInBy" + "b2ZpbGVOYW1lIiA6ICJBbGV4IiwKICAic2lnbmF0dXJlUmVxdWlyZWQiIDogdHJ1ZSwKICAidGV4dHVyZXMiIDogewogICAgIlNLSU4iIDogewogICAgICAi" + "dXJsIiA6ICJodHRwOi8vdGV4dHVyZXMubWluZWNyYWZ0Lm5ldC90ZXh0dXJlLzQ2YWNkMDZlODQ4M2IxNzZlOGVhMzlmYzEyZmUxMDVlYjNhMmE0OTcwZjUx" + "MDAwNTdlOWQ4NGQ0YjYwYmRmYTciLAogICAgICAibWV0YWRhdGEiIDogewogICAgICAgICJtb2RlbCIgOiAic2xpbSIKICAgICAgfQogICAgfQogIH0KfQ==" + "|AoTmEMsfqA0nc+u12ouOk3yiWQRCZcMbciRamwFaYuSdfCKCDKk2GYnFrDR5OBTGFkxSvnicx4P2NjLFVYOBsLserEkwUIYjlJ7ngfeE/oojXcLcVpDnx/z" + "2Whz8idleDisxrowf9E84Is1bsfo1+AnQfbEpGmkmJEX4eZFHLpt9ZoNIps7geiOKN+aVFbxGH9AIQFiWXnnR/1P3Gy4UH8h44ugdUVPXMYeiThcHpE/ric3" + "271JMTj2Cj+vJSZTtvwx2lzIIHToSqEzjMg2d1kbD1giIQ80PXltPyG+Blk1wndaCaHvDkVsr2f53ahezQMccdVg1ZJrHRH4vUtfS1R5L8+xV9azObWQhEyu" + "Fyjwcr8EP9D/ZavitR3CwMqp99VR3/mOyaOuQRVPiGOKvdO5YrixJOT0zM6/kdV36kZXvsMMR0AmHL1WPJn0todcngjl0cTeckuRu1Uk49BfS3aa7CrLIycg" + "1f5nonlmvw3DqSX8ioA7WIjpG8E0tU8la06Jg0iaTWisz5Ve80t04gkEaPxEW54e9tOG7lKqOH+uBPibDUl0usXjb9Ym1XMr9hO5uHUCuGaf50/HWDxCKuSy" + "f5t8XfilixHOvLVQqUUpvY+/9cni+DSi2XufiFfyP4sFo/VV1/RXaTzFXChLO4HraESxshjRe9tfePGhFW7M="
	);

	// Global
	public volatile boolean enabled = true;

	// Player decoys
	public boolean playersEnabled = true;
	public int decoysPerPlayer = 48;
	public double minRadius = 2.5;
	public double nearRadius = 7.0;
	public double farRadius = 15.0;
	public double radius = 24.0;
	public double nearWeight = 0.35;
	public double midWeight = 0.35;
	public double farWeight = 0.30;
	public double minHeight = -6.0;
	public double maxHeight = 10.0;
	public double sideBySideChance = 0.35;
	public int sideBySideMinCount = 2;
	public int sideBySideMaxCount = 5;
	public double sideBySideSpacing = 0.7;
	public double sideBySideSpacingJitter = 0.15;
	public double sideBySideHeightJitter = 0.35;
	public double sideBySideRadiusJitter = 0.35;
	public boolean invisible = true;
	public boolean listed = false;
	public int updateIntervalTicks = 2;
	public double orbitSpeed = 0.45;
	public double orbitSpeedVariance = 0.55;
	public double stationaryChance = 0.35;
	public double stationaryDriftRadius = 0.75;
	public double orbitRadiusAmplitude = 2.5;
	public double orbitRadiusFrequencyMin = 0.15;
	public double orbitRadiusFrequencyMax = 0.60;
	public double bobAmplitudeMin = 0.15;
	public double bobAmplitudeMax = 0.80;
	public double bobFrequencyMin = 0.6;
	public double bobFrequencyMax = 2.2;
	public float pitchJitter = 8.0F;
	public float pitchMin = -60.0F;
	public float pitchMax = 60.0F;
	public float playerHealth = 20.0F;
	public double crouchChance = 0.20;
	public int crouchToggleMinTicks = 60;
	public int crouchToggleMaxTicks = 300;
	public int actionIntervalMinTicks = 40;
	public int actionIntervalMaxTicks = 240;
	public double offhandSwingChance = 0.25;
	public int latencyMin = 15;
	public int latencyMax = 235;
	public double adventureChance = 0.125;
	public int skinPartsMin = 0;
	public int skinPartsMax = 127;
	public int skinPartsRequiredMask = 64;
	public double nameNumberChance = 0.25;
	public int nameMaxLength = 16;
	public List<String> namePrefixes = new ArrayList<>(DEFAULT_PREFIXES);
	public List<String> nameSuffixes = new ArrayList<>(DEFAULT_SUFFIXES);
	public int spawnBatchPerTick = 8;
	public int decoyLifetimeSeconds = 0;
	public boolean playerWander = true;
	public boolean playerGroundSnap = true;
	public double playerWanderSpeed = 0.15;
	public double playerWanderRadius = 6.0;
	public double playerPauseChance = 0.35;
	public int playerPauseMinTicks = 20;
	public int playerPauseMaxTicks = 80;
	public double playerDespawnMargin = 16.0;
	public List<String> skinTextures = new ArrayList<>(DEFAULT_SKIN_TEXTURES);

	// Fake mobs
	public boolean fakeMobsEnabled = true;
	public int fakeMobsPerPlayer = 16;
	public List<String> mobTypes = new ArrayList<>(DEFAULT_MOB_TYPES);
	public boolean mobInvisible = true;
	public float mobHealth = 20.0F;
	public double mobMinRadius = 2.0;
	public double mobRadius = 20.0;
	public double mobMinHeight = -5.0;
	public double mobMaxHeight = 10.0;
	public double mobOrbitSpeed = 0.25;
	public double mobOrbitSpeedVariance = 0.55;
	public double mobOrbitRadiusAmplitude = 1.5;
	public double mobBobAmplitude = 0.3;
	public double mobBobFrequency = 0.5;
	public float mobPitchJitter = 10.0F;
	public float mobPitchMin = -60.0F;
	public float mobPitchMax = 60.0F;
	public int mobUpdateIntervalTicks = 2;
	public int mobSpawnBatchPerTick = 4;
	public int mobLifetimeSeconds = 0;
	public int mobResendTicks = 0;
	public boolean mobWander = true;
	public boolean mobGroundSnap = true;
	public double mobWanderSpeed = 0.12;
	public double mobWanderRadius = 6.0;
	public double mobPauseChance = 0.35;
	public int mobPauseMinTicks = 20;
	public int mobPauseMaxTicks = 80;
	public double mobDespawnMargin = 16.0;

	// Fake items
	public boolean fakeItemsEnabled = true;
	public int fakeItemsPerPlayer = 12;
	public List<String> itemTypes = new ArrayList<>(DEFAULT_ITEM_TYPES);
	public int fakeItemStackCountMin = 1;
	public int fakeItemStackCountMax = 16;
	public double fakeItemMinRadius = 2.0;
	public double fakeItemRadius = 16.0;
	public double fakeItemMinHeight = -8.0;
	public double fakeItemMaxHeight = 6.0;
	public boolean fakeItemBury = true;
	public boolean fakeItemRequireEnclosed = true;
	public double fakeItemDespawnMargin = 16.0;
	public int fakeItemSpawnBatchPerTick = 4;
	public int fakeItemLifetimeSeconds = 0;
	public int fakeItemResendTicks = 100;

	// Fake blocks (buried ores for block ESP / Xray)
	public boolean fakeBlocksEnabled = true;
	public int fakeBlocksPerPlayer = 24;
	public List<String> blockTypes = new ArrayList<>(DEFAULT_BLOCK_TYPES);
	public double fakeBlockMinRadius = 3.0;
	public double fakeBlockRadius = 24.0;
	public double fakeBlockMinHeight = -24.0;
	public double fakeBlockMaxHeight = -2.0;
	public boolean fakeBlockRequireSolid = true;
	public boolean fakeBlockRequireEnclosed = true;
	public double fakeBlockDespawnMargin = 16.0;
	public int fakeBlockBatchPerTick = 8;
	public int fakeBlockResendTicks = 100;
	public int fakeBlockLifetimeSeconds = 0;

	// Fake storage block entities
	public boolean fakeStorageEnabled = true;
	public int fakeStoragePerPlayer = 12;
	public List<String> storageTypes = new ArrayList<>(DEFAULT_STORAGE_TYPES);
	public double fakeStorageMinRadius = 3.0;
	public double fakeStorageRadius = 20.0;
	public double fakeStorageMinHeight = -8.0;
	public double fakeStorageMaxHeight = 6.0;
	public boolean fakeStorageRequireSolid = true;
	public boolean fakeStorageRequireEnclosed = true;
	public boolean fakeStorageIncludeItems = true;
	public int fakeStorageItemCountMin = 1;
	public int fakeStorageItemCountMax = 12;
	public List<String> storageLootItems = new ArrayList<>(DEFAULT_STORAGE_LOOT);
	public double fakeStorageDespawnMargin = 16.0;
	public int fakeStorageBatchPerTick = 4;
	public int fakeStorageResendTicks = 100;
	public int fakeStorageLifetimeSeconds = 0;

	// Real block masking (anti-Xray / anti-BlockESP / anti-StorageESP)
	public volatile boolean hideRealOres = true;
	public List<String> hiddenOreTypes = new ArrayList<>(DEFAULT_BLOCK_TYPES);
	public String oreMaskFiller = "auto";
	public volatile boolean hideRealStorage = true;
	public List<String> hiddenStorageTypes = new ArrayList<>(DEFAULT_HIDDEN_STORAGE_TYPES);
	public String storageMaskFiller = "auto";
	public volatile boolean storageMaskBlockStates = true;
	public volatile boolean visibilityAwareMasking = true;
	public double visibilityMaxDistance = 64.0;
	public volatile boolean visibilityEntityCulling = true;
	public double visibilityEntityMaxDistance = 96.0;
	public int visibilityUpdateIntervalTicks = 2;
	public int visibilityChecksPerTick = 64;
	public int visibilityEntityChecksPerTick = 32;

	public static AntiEspConfig load() {
		AntiEspConfig config = new AntiEspConfig();
		if (Files.isRegularFile(PATH)) {
			try {
				String json = Files.readString(PATH, StandardCharsets.UTF_8);
				AntiEspConfig loaded = GSON.fromJson(json, AntiEspConfig.class);
				if (loaded != null) {
					config = loaded;
				}
			} catch (Exception e) {
				AntiEsp.LOGGER.warn("Failed to read {}, using defaults", PATH, e);
			}
		}
		config.sanitize();
		config.save();
		return config;
	}

	public void save() {
		try {
			Files.createDirectories(PATH.getParent());
			Files.writeString(PATH, GSON.toJson(this), StandardCharsets.UTF_8);
		} catch (IOException e) {
			AntiEsp.LOGGER.warn("Failed to write {}", PATH, e);
		}
	}

	public void sanitize() {
		decoysPerPlayer = clampInt(decoysPerPlayer, 0, 256);
		radius = clampDouble(radius, 1.0, 64.0);
		minRadius = clampDouble(minRadius, 0.5, radius);
		nearRadius = clampDouble(nearRadius, minRadius, radius);
		farRadius = clampDouble(farRadius, nearRadius, radius);
		nearWeight = clampDouble(nearWeight, 0.0, 100.0);
		midWeight = clampDouble(midWeight, 0.0, 100.0);
		farWeight = clampDouble(farWeight, 0.0, 100.0);
		if (nearWeight + midWeight + farWeight <= 0.0) {
			nearWeight = 0.35;
			midWeight = 0.35;
			farWeight = 0.30;
		}
		minHeight = clampDouble(minHeight, -128.0, 128.0);
		maxHeight = clampDouble(maxHeight, minHeight, 128.0);
		sideBySideChance = clampDouble(sideBySideChance, 0.0, 1.0);
		sideBySideMinCount = clampInt(sideBySideMinCount, 1, 64);
		sideBySideMaxCount = clampInt(sideBySideMaxCount, sideBySideMinCount, 64);
		sideBySideSpacing = clampDouble(sideBySideSpacing, 0.0, 16.0);
		sideBySideSpacingJitter = clampDouble(sideBySideSpacingJitter, 0.0, 16.0);
		sideBySideHeightJitter = clampDouble(sideBySideHeightJitter, 0.0, 32.0);
		sideBySideRadiusJitter = clampDouble(sideBySideRadiusJitter, 0.0, 32.0);
		updateIntervalTicks = clampInt(updateIntervalTicks, 1, 200);
		orbitSpeed = clampDouble(orbitSpeed, 0.0, 3.0);
		orbitSpeedVariance = clampDouble(orbitSpeedVariance, 0.0, 0.95);
		stationaryChance = clampDouble(stationaryChance, 0.0, 1.0);
		stationaryDriftRadius = clampDouble(stationaryDriftRadius, 0.0, 16.0);
		orbitRadiusAmplitude = clampDouble(orbitRadiusAmplitude, 0.0, 32.0);
		orbitRadiusFrequencyMin = clampDouble(orbitRadiusFrequencyMin, 0.0, 10.0);
		orbitRadiusFrequencyMax = clampDouble(orbitRadiusFrequencyMax, orbitRadiusFrequencyMin, 10.0);
		bobAmplitudeMin = clampDouble(bobAmplitudeMin, 0.0, 16.0);
		bobAmplitudeMax = clampDouble(bobAmplitudeMax, bobAmplitudeMin, 16.0);
		bobFrequencyMin = clampDouble(bobFrequencyMin, 0.0, 20.0);
		bobFrequencyMax = clampDouble(bobFrequencyMax, bobFrequencyMin, 20.0);
		pitchJitter = (float) clampDouble(pitchJitter, 0.0, 90.0);
		pitchMin = (float) clampDouble(pitchMin, -90.0, 90.0);
		pitchMax = (float) clampDouble(pitchMax, pitchMin, 90.0);
		playerHealth = (float) clampDouble(playerHealth, 1.0, 1024.0);
		crouchChance = clampDouble(crouchChance, 0.0, 1.0);
		crouchToggleMinTicks = clampInt(crouchToggleMinTicks, 1, 20000);
		crouchToggleMaxTicks = clampInt(crouchToggleMaxTicks, crouchToggleMinTicks, 20000);
		actionIntervalMinTicks = clampInt(actionIntervalMinTicks, 1, 20000);
		actionIntervalMaxTicks = clampInt(actionIntervalMaxTicks, actionIntervalMinTicks, 20000);
		offhandSwingChance = clampDouble(offhandSwingChance, 0.0, 1.0);
		latencyMin = clampInt(latencyMin, 0, 2000);
		latencyMax = clampInt(latencyMax, latencyMin, 2000);
		adventureChance = clampDouble(adventureChance, 0.0, 1.0);
		skinPartsMin = clampInt(skinPartsMin, 0, 127);
		skinPartsMax = clampInt(skinPartsMax, skinPartsMin, 127);
		skinPartsRequiredMask = clampInt(skinPartsRequiredMask, 0, 127);
		nameNumberChance = clampDouble(nameNumberChance, 0.0, 1.0);
		nameMaxLength = clampInt(nameMaxLength, 3, 16);
		namePrefixes = normalizeList(namePrefixes, DEFAULT_PREFIXES, true, false);
		nameSuffixes = normalizeList(nameSuffixes, DEFAULT_SUFFIXES, true, true);
		spawnBatchPerTick = clampInt(spawnBatchPerTick, 1, 128);
		decoyLifetimeSeconds = clampInt(decoyLifetimeSeconds, 0, 86400);
		playerWanderSpeed = clampDouble(playerWanderSpeed, 0.01, 1.0);
		playerWanderRadius = clampDouble(playerWanderRadius, 0.5, 64.0);
		playerPauseChance = clampDouble(playerPauseChance, 0.0, 1.0);
		playerPauseMinTicks = clampInt(playerPauseMinTicks, 0, 12000);
		playerPauseMaxTicks = clampInt(playerPauseMaxTicks, playerPauseMinTicks, 12000);
		playerDespawnMargin = clampDouble(playerDespawnMargin, 0.0, 256.0);
		skinTextures = normalizeList(skinTextures, DEFAULT_SKIN_TEXTURES, false, false);

		// Fake mobs
		fakeMobsPerPlayer = clampInt(fakeMobsPerPlayer, 0, 256);
		mobTypes = normalizeList(mobTypes, DEFAULT_MOB_TYPES, false, false);
		if (matchesLegacyDefaults(mobTypes)) {
			mobTypes = new ArrayList<>(DEFAULT_MOB_TYPES);
		}
		mobHealth = (float) clampDouble(mobHealth, 1.0, 1024.0);
		mobMinRadius = clampDouble(mobMinRadius, 0.5, 64.0);
		mobRadius = clampDouble(mobRadius, mobMinRadius, 64.0);
		mobMinHeight = clampDouble(mobMinHeight, -128.0, 128.0);
		mobMaxHeight = clampDouble(mobMaxHeight, mobMinHeight, 128.0);
		mobOrbitSpeed = clampDouble(mobOrbitSpeed, 0.0, 3.0);
		mobOrbitSpeedVariance = clampDouble(mobOrbitSpeedVariance, 0.0, 0.95);
		mobOrbitRadiusAmplitude = clampDouble(mobOrbitRadiusAmplitude, 0.0, 32.0);
		mobBobAmplitude = clampDouble(mobBobAmplitude, 0.0, 16.0);
		mobBobFrequency = clampDouble(mobBobFrequency, 0.0, 20.0);
		mobPitchJitter = (float) clampDouble(mobPitchJitter, 0.0, 90.0);
		mobPitchMin = (float) clampDouble(mobPitchMin, -90.0, 90.0);
		mobPitchMax = (float) clampDouble(mobPitchMax, mobPitchMin, 90.0);
		mobUpdateIntervalTicks = clampInt(mobUpdateIntervalTicks, 1, 200);
		mobSpawnBatchPerTick = clampInt(mobSpawnBatchPerTick, 1, 128);
		mobLifetimeSeconds = clampInt(mobLifetimeSeconds, 0, 86400);
		mobResendTicks = clampInt(mobResendTicks, 0, 20000);
		mobWanderSpeed = clampDouble(mobWanderSpeed, 0.01, 1.0);
		mobWanderRadius = clampDouble(mobWanderRadius, 0.5, 64.0);
		mobPauseChance = clampDouble(mobPauseChance, 0.0, 1.0);
		mobPauseMinTicks = clampInt(mobPauseMinTicks, 0, 12000);
		mobPauseMaxTicks = clampInt(mobPauseMaxTicks, mobPauseMinTicks, 12000);
		mobDespawnMargin = clampDouble(mobDespawnMargin, 0.0, 256.0);

		// Fake items
		fakeItemsPerPlayer = clampInt(fakeItemsPerPlayer, 0, 256);
		itemTypes = normalizeList(itemTypes, DEFAULT_ITEM_TYPES, false, false);
		fakeItemStackCountMin = clampInt(fakeItemStackCountMin, 1, 64);
		fakeItemStackCountMax = clampInt(fakeItemStackCountMax, fakeItemStackCountMin, 64);
		fakeItemMinRadius = clampDouble(fakeItemMinRadius, 0.5, 64.0);
		fakeItemRadius = clampDouble(fakeItemRadius, fakeItemMinRadius, 64.0);
		fakeItemMinHeight = clampDouble(fakeItemMinHeight, -128.0, 128.0);
		fakeItemMaxHeight = clampDouble(fakeItemMaxHeight, fakeItemMinHeight, 128.0);
		fakeItemDespawnMargin = clampDouble(fakeItemDespawnMargin, 0.0, 256.0);
		fakeItemSpawnBatchPerTick = clampInt(fakeItemSpawnBatchPerTick, 1, 128);
		fakeItemLifetimeSeconds = clampInt(fakeItemLifetimeSeconds, 0, 86400);
		fakeItemResendTicks = clampInt(fakeItemResendTicks, 0, 20000);

		// Fake blocks
		fakeBlocksPerPlayer = clampInt(fakeBlocksPerPlayer, 0, 256);
		blockTypes = normalizeList(blockTypes, DEFAULT_BLOCK_TYPES, false, false);
		fakeBlockMinRadius = clampDouble(fakeBlockMinRadius, 0.5, 64.0);
		fakeBlockRadius = clampDouble(fakeBlockRadius, fakeBlockMinRadius, 64.0);
		fakeBlockMinHeight = clampDouble(fakeBlockMinHeight, -128.0, 128.0);
		fakeBlockMaxHeight = clampDouble(fakeBlockMaxHeight, fakeBlockMinHeight, 128.0);
		fakeBlockDespawnMargin = clampDouble(fakeBlockDespawnMargin, 0.0, 256.0);
		fakeBlockBatchPerTick = clampInt(fakeBlockBatchPerTick, 1, 128);
		fakeBlockResendTicks = clampInt(fakeBlockResendTicks, 0, 20000);
		fakeBlockLifetimeSeconds = clampInt(fakeBlockLifetimeSeconds, 0, 86400);

		// Fake storage
		fakeStoragePerPlayer = clampInt(fakeStoragePerPlayer, 0, 256);
		storageTypes = normalizeList(storageTypes, DEFAULT_STORAGE_TYPES, false, false);
		fakeStorageMinRadius = clampDouble(fakeStorageMinRadius, 0.5, 64.0);
		fakeStorageRadius = clampDouble(fakeStorageRadius, fakeStorageMinRadius, 64.0);
		fakeStorageMinHeight = clampDouble(fakeStorageMinHeight, -128.0, 128.0);
		fakeStorageMaxHeight = clampDouble(fakeStorageMaxHeight, fakeStorageMinHeight, 128.0);
		fakeStorageItemCountMin = clampInt(fakeStorageItemCountMin, 0, 27);
		fakeStorageItemCountMax = clampInt(fakeStorageItemCountMax, fakeStorageItemCountMin, 27);
		storageLootItems = normalizeList(storageLootItems, DEFAULT_STORAGE_LOOT, false, false);
		fakeStorageDespawnMargin = clampDouble(fakeStorageDespawnMargin, 0.0, 256.0);
		fakeStorageBatchPerTick = clampInt(fakeStorageBatchPerTick, 1, 128);
		fakeStorageResendTicks = clampInt(fakeStorageResendTicks, 0, 20000);
		fakeStorageLifetimeSeconds = clampInt(fakeStorageLifetimeSeconds, 0, 86400);

		// Real block masking
		hiddenOreTypes = normalizeList(hiddenOreTypes, DEFAULT_BLOCK_TYPES, false, false);
		oreMaskFiller = normalizeFiller(oreMaskFiller);
		hiddenStorageTypes = normalizeList(hiddenStorageTypes, DEFAULT_HIDDEN_STORAGE_TYPES, false, false);
		storageMaskFiller = normalizeFiller(storageMaskFiller);
		visibilityMaxDistance = clampDouble(visibilityMaxDistance, 8.0, 256.0);
		visibilityEntityMaxDistance = clampDouble(visibilityEntityMaxDistance, 8.0, 256.0);
		visibilityUpdateIntervalTicks = clampInt(visibilityUpdateIntervalTicks, 1, 40);
		visibilityChecksPerTick = clampInt(visibilityChecksPerTick, 1, 4096);
		visibilityEntityChecksPerTick = clampInt(visibilityEntityChecksPerTick, 1, 4096);
	}

	public boolean validateMaskFillers() {
		String ore = validateFiller(normalizeFiller(oreMaskFiller));
		String storage = validateFiller(normalizeFiller(storageMaskFiller));
		if (!ore.equals(oreMaskFiller) || !storage.equals(storageMaskFiller)) {
			oreMaskFiller = ore;
			storageMaskFiller = storage;
			return true;
		}
		return false;
	}

	private static String normalizeFiller(String raw) {
		if (raw == null) {
			return "auto";
		}
		String value = raw.trim().toLowerCase(Locale.ROOT);
		if (value.isEmpty() || value.equals("auto")) {
			return "auto";
		}
		return value;
	}

	private static String validateFiller(String value) {
		if ("auto".equals(value)) {
			return "auto";
		}
		try {
			Identifier id = Identifier.tryParse(value.contains(":") ? value : "minecraft:" + value);
			if (id == null) {
				return "auto";
			}
			Block block = BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
			if (block == null || block.defaultBlockState().isAir()) {
				return "auto";
			}
			return value;
		} catch (Throwable t) {
			// Registry may not be available yet during early mod initialization.
			return value;
		}
	}

	private static int clampInt(int value, int min, int max) {
		return Math.max(min, Math.min(max, value));
	}

	private static double clampDouble(double value, double min, double max) {
		if (!Double.isFinite(value)) {
			return min;
		}
		return Math.max(min, Math.min(max, value));
	}

	private static boolean matchesLegacyDefaults(List<String> list) {
		if (list == null || list.size() != LEGACY_DEFAULT_MOB_TYPES.size()) {
			return false;
		}
		for (int i = 0; i < list.size(); i++) {
			if (!LEGACY_DEFAULT_MOB_TYPES.get(i).equalsIgnoreCase(list.get(i))) {
				return false;
			}
		}
		return true;
	}

	private static List<String> normalizeList(List<String> list, List<String> defaults, boolean fallbackWhenEmpty, boolean keepEmpty) {
		if (list == null) {
			return new ArrayList<>(defaults);
		}
		List<String> out = new ArrayList<>();
		for (String raw : list) {
			if (raw == null) {
				continue;
			}
			String value = raw.trim();
			if (value.isEmpty()) {
				if (keepEmpty) {
					out.add("");
				}
				continue;
			}
			out.add(value);
		}
		if (out.isEmpty() && fallbackWhenEmpty) {
			return new ArrayList<>(defaults);
		}
		return out;
	}
}
