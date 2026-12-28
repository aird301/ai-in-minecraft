package ai.mod.net;

import net.fabricmc.api.ModInitializer;

import net.minecraft.resources.Identifier;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.Arrays;
import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.biome.Biome;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.EquipmentSlot;
import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.models.ChatModel;
import com.openai.models.responses.ResponseCreateParams;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import java.util.HashMap;
import net.minecraft.world.level.StructureManager;
import java.util.Map;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.food.FoodProperties;
import java.util.stream.Collectors;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;

public class AIInMinecraft implements ModInitializer {
	public static final String MOD_ID = "ai-in-minecraft";

	// This logger is used to write text to the console and the log file.
	// It is considered best practice to use your mod id as the logger's name.
	// That way, it's clear which mod wrote info, warnings, and errors.
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		// This code runs as soon as Minecraft is in a mod-load-ready state.
		// However, some things (like resources) may still be uninitialized.
		// Proceed with mild caution.
		LOGGER.info("Hello Fabric world!");


		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			dispatcher.register(Commands.literal("hello")
					.executes(context -> {
						context.getSource().sendSuccess(() -> Component.literal("Hello! This is AI in Minecraft"), false);
						return 1;
					})); // command that says hello to AI and AI replies back
			dispatcher.register(Commands.literal("ask")
					.then(Commands.argument("question", StringArgumentType.greedyString())
							.executes(context -> {
								String question = StringArgumentType.getString(context, "question").toLowerCase().trim();
								ServerPlayer player = context.getSource().getPlayerOrException();

								boolean wearingArmor =
										!player.getItemBySlot(EquipmentSlot.HEAD).isEmpty()
												|| !player.getItemBySlot(EquipmentSlot.CHEST).isEmpty()
												|| !player.getItemBySlot(EquipmentSlot.LEGS).isEmpty()
												|| !player.getItemBySlot(EquipmentSlot.FEET).isEmpty();

								ItemStack mainHand = player.getMainHandItem();
								ItemStack offHand = player.getOffhandItem();



								List<LivingEntity> nearbyMobs = player.level().getEntitiesOfClass(
										LivingEntity.class,
										player.getBoundingBox().inflate(10),
										entity -> entity != player
								);

								boolean dangerNearby = nearbyMobs.stream()
										.anyMatch(entity -> entity instanceof Monster);

								String mainHandName = mainHand.isEmpty()
										? "Empty"
										: mainHand.getHoverName().getString();

								String offHandName = offHand.isEmpty()
										? "Empty"
										: offHand.getHoverName().getString();

								String advice = "";


								String nearbyMobNames = nearbyMobs.isEmpty()
										? "None"
										: nearbyMobs.stream()
										.map(entity -> entity.getType().getDescription().getString())
										.distinct()
										.collect(Collectors.joining(", "));

								int mobCount = nearbyMobs.size();
								int totalItems = 0;
								int foodCount = 0;
								for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
									ItemStack stack = player.getInventory().getItem(i);

									totalItems += stack.getCount();
									if (stack.has(net.minecraft.core.component.DataComponents.FOOD)) {
										foodCount += stack.getCount();
									}
								}

								boolean hasArmorInInventory = false;

								for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
									ItemStack stack = player.getInventory().getItem(i);

									if (stack.has(net.minecraft.core.component.DataComponents.EQUIPPABLE)) {
										hasArmorInInventory = true;
										break;
									}
								}

								boolean hasShieldInInventory = false;

								for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
									ItemStack stack = player.getInventory().getItem(i);

									if (stack.is(net.minecraft.world.item.Items.SHIELD)) {
										hasShieldInInventory = true;
										break;
									}
								}



								int hunger = player.getFoodData().getFoodLevel();

								float health = player.getHealth();

								double x = player.getX();
								double y = player.getY();
								double z = player.getZ();
								long time = player.level().getOverworldClockTime() % 24000;
								boolean isNight = time >= 13000 && time < 23000;
								String response = "";
								boolean isRaining = player.level().isRaining();
								boolean isThundering = player.level().isThundering();
								boolean isSnowing = isRaining &&
										player.level().getBiome(player.blockPosition())
												.value().getPrecipitationAt(player.blockPosition(), 0)
												== Biome.Precipitation.SNOW;

								StringBuilder inventory = new StringBuilder();
								String weatherStatus;

								if (isThundering) {
									weatherStatus = "There is a thunderstorm.";
								} else if (isSnowing) {
									weatherStatus = "It is snowing.";
								} else if (isRaining) {
									weatherStatus = "It is raining.";

								} else {
									weatherStatus = "The weather is clear.";
								}


								double nearestHostileDistance = nearbyMobs.stream()
										.filter(entity -> entity instanceof Monster)
										.mapToDouble(player::distanceTo)
										.min()
										.orElse(-1);

								boolean animalsNearby = nearbyMobs.stream()
										.anyMatch(entity -> entity instanceof Animal);

								// Hostile mob warning
								if (dangerNearby && nearestHostileDistance <= 4
										&& health <= 8.0f && hunger <= 6) {
									advice += "URGENT: A hostile mob is very close, and your health and hunger are low! Escape to safety. ";
								}
								else if (dangerNearby && nearestHostileDistance <= 4 && health <= 8.0f) {
									advice += "URGENT: A hostile mob is very close and your health is low! Escape immediately. ";
								}
								else if (dangerNearby && health <= 8.0f && hunger <= 6) {
									advice += "URGENT: Your health and hunger are low, and hostile mobs are nearby! Escape to safety first. ";
								}
								else if (dangerNearby && health <= 8.0f) {
									advice += "URGENT: Your health is low and hostile mobs are nearby! Prioritize escaping to safety. ";
								}
								else if (dangerNearby && hunger <= 6) {
									if (foodCount > 0) {
										advice += "Hostile mobs are nearby and your hunger is low! Eat some food when it is safe. ";
									} else {
										advice += "Hostile mobs are nearby and your hunger is low! Stay safe and look for food when possible. ";
									}
								}
								else if (dangerNearby && nearestHostileDistance <= 4) {
									advice += "A hostile mob is very close! Be careful. ";
								}
								else if (dangerNearby) {
									advice += "Warning! Hostile mobs are nearby. Be careful! ";
								}
								else if (health <= 8.0f && hunger <= 6) {
									advice += "Your health and hunger are low! Find a safe place to recover and look for food. ";
								}
								else if (health <= 8.0f) {
									advice += "Your health is low! Find a safe place and avoid combat. ";
								}
								else if (hunger <= 6) {
									if (foodCount > 0) {
										advice += "Your hunger is low! Consider eating some food. ";
									} else {
										advice += "Your hunger is low and you have no food! Look for food. ";
									}
								}

								if (dangerNearby) {
									if (nearestHostileDistance <= 4) {
										if (!wearingArmor && hasArmorInInventory) {
											advice += "You have armor in your inventory but aren't wearing any! Equip it for protection. ";
										}
										else if (!wearingArmor) {
											advice += "You have no armor equipped! Find protection. ";
										}

										if (mainHand.isEmpty()) {
											advice += "Your main hand is empty! Equip a weapon if available. ";
										}
									}
									else {
										if (!wearingArmor && hasArmorInInventory) {
											advice += "You have armor in your inventory but aren't wearing any! Equip it for protection. ";
										}
										else if (!wearingArmor) {
											advice += "Consider equipping armor before fighting. ";
										}

										if (mainHand.isEmpty()) {
											advice += "Consider carrying a weapon. ";
										}
									}

									if (offHand.isEmpty() && hasShieldInInventory) {
										advice += "You have a shield in your inventory! Consider equipping it in your offhand for extra protection. ";
									}
									else if (offHand.isEmpty()) {
										advice += "Consider carrying a shield for extra protection. ";
									}
								}

								long timeOfDay = player.level().getDefaultClockTime() % 24000;



								boolean approachingNight = timeOfDay >= 12000 && timeOfDay < 13000;
								boolean nighttime = timeOfDay >= 13000 && timeOfDay < 23000;

								if (!dangerNearby) {
									if (approachingNight) {
										advice += "Night is approaching! Consider finding shelter. ";
									}
									else if (nighttime) {
										advice += "It is nighttime. Be cautious when exploring. ";
									}
								}

								BlockPos playerPos = player.blockPosition();

								StructureManager structureManager = player.level().structureManager();


								var structureRegistry = player.level().registryAccess()
										.lookupOrThrow(Registries.STRUCTURE);


								boolean villageNearby = false;

								for (int scanX = playerPos.getX() - 64;
									 scanX <= playerPos.getX() + 64; scanX += 16) {

									for (int scanZ = playerPos.getZ() - 64;
										 scanZ <= playerPos.getZ() + 64; scanZ += 16) {

										BlockPos checkPos = new BlockPos(scanX, playerPos.getY(), scanZ);

										var structures = structureManager.getAllStructuresAt(checkPos);

										boolean foundVillage = structures.keySet().stream()
												.anyMatch(structure ->
														structureRegistry.getKey(structure).toString()
																.startsWith("minecraft:village_")
												);

										if (foundVillage) {
											villageNearby = true;
											break;
										}
									}

									if (villageNearby) {
										break;
									}
								}





								if (villageNearby) {
									advice += "You are near a village! You can find villagers to trade with and beds to rest in. ";
								}

								// Animal resource suggestions
								if (animalsNearby) {
									if (nearbyMobNames.contains("Cow")) {
										advice += "There are cows nearby. You can gather food. ";
									}

									if (nearbyMobNames.contains("Sheep")) {
										advice += "There are sheep nearby. You can collect wool. ";
									}

									if (nearbyMobNames.contains("Chicken")) {
										advice += "There are chickens nearby. You can gather food. ";
									}

									if (nearbyMobNames.contains("Pig")) {
										advice += "There are pigs nearby. You can gather food. ";
									}

									if (nearbyMobNames.contains("Rabbit")) {
										advice += "There are rabbits nearby. You can gather food. ";
									}

									if (nearbyMobNames.contains("Horse")) {
										advice += "There are horses nearby. You can use them for transportation. ";
									}
								}

								// Villager suggestions
								if (nearbyMobNames.contains("Villager")) {
									advice += "There are villagers nearby! You can trade with them for useful items. ";
								}

								// Nothing nearby
								if (advice.isEmpty()) {
									advice = "No notable nearby animals or monsters detected.";
								}


								player.sendSystemMessage(
										Component.literal("Nearby entities: " + nearbyMobNames)
								);

								for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
									ItemStack item = player.getInventory().getItem(i);

									if (!item.isEmpty()) {
										if (inventory.length() > 0) {
											inventory.append(", ");
										}

										inventory.append(item.getHoverName().getString())
												.append(" x")
												.append(item.getCount());
									}
								}

								String biome = player.level()
										.getBiome(player.blockPosition())
										.unwrapKey()
										.map(key -> key.identifier().getPath())
										.orElse("unknown");
								boolean showContext = false;
								boolean showHelp = false;

								int hostileMobCount = 0;

								for (Entity entity : player.level().getEntities(
										player, player.getBoundingBox().inflate(10))) {
									if (entity instanceof Monster) {
										hostileMobCount++;
									}
								}

								Map<String, Integer> nearbyHostileEntities = new HashMap<>();

								for (Entity entity : player.level().getEntities(
										player, player.getBoundingBox().inflate(10))) {

									if (entity instanceof Monster) {
										String name = entity.getName().getString();

										nearbyHostileEntities.put(
												name,
												nearbyHostileEntities.getOrDefault(name, 0) + 1
										);
									}
								}


								if (question.contains("position")
										|| question.contains("location")
										|| question.contains("coordinates")
										|| question.contains("where am i")
										|| question.contains("where am i standing")
										|| question.contains("my coords")
										|| question.contains("my position")) {

									response = "LOCATION\n"
											+ "Your current coordinates are:\n"
											+ "X: " + x + "\n"
											+ "Y: " + y + "\n"
											+ "Z: " + z;
								}
								else if (question.contains("animals")
										|| question.contains("animal")
										|| question.contains("villagers")
										|| question.contains("villager")
										|| question.contains("cows")
										|| question.contains("sheep")
										|| question.contains("chickens")
										|| question.contains("pigs")) {

									response = "NEARBY ANIMALS AND VILLAGERS\n"
											+ "Nearby entities: " + nearbyMobNames;

									if (nearbyMobNames.contains("Villager")) {
										response += "\nThere are villagers nearby! You can trade with them for useful items.";
									}
								}
								else if (question.contains("armor")
										|| question.contains("armour")
										|| question.contains("main hand")
										|| question.contains("offhand")
										|| question.contains("off hand")
										|| question.contains("equipment")
										|| question.contains("shield")) {

									response = "EQUIPMENT\n"
											+ "Armor equipped: " + (wearingArmor ? "Yes" : "No") + "\n"
											+ "Main hand: " + mainHandName + "\n"
											+ "Off hand: " + offHandName;
								}
								else if (question.contains("biome")
										|| question.contains("environment")|| question.contains("what area")
										|| question.contains("what kind of area")
										|| question.contains("what terrain")
										|| question.contains("surroundings")) {

									String biomeName = biome.replace("_", " ");

									String[] words = biomeName.split(" ");
									StringBuilder formattedBiome = new StringBuilder();

									for (String word : words) {
										formattedBiome.append(word.substring(0, 1).toUpperCase())
												.append(word.substring(1))
												.append(" ");
									}

									biomeName = formattedBiome.toString().trim();

									response = "ENVIRONMENT\n"
											+ "You're currently in the "
											+ biomeName + " biome.";
								}
								else if (question.contains("hunger")
										|| question.contains("hungry")
										|| question.contains("food level")
										|| question.contains("need to eat")
										|| question.contains("food bar")){

									response = "HUNGER\n"
											+ "Your hunger level is "
											+ hunger + "/20.";
								}
								else if (question.contains("weather")
										|| question.contains("raining")
										|| question.contains("thundering")
										|| question.contains("snowing")
										|| question.contains("forecast")
										|| question.contains("outside")
										|| question.contains("is it sunny")
										|| question.contains("is it clear")) {

									response = "WEATHER\n"
											+ weatherStatus;
								}
//
								else if (question.contains("context"))
								{
									showContext = true;
									response = "";
								}
								else if (question.contains("situation")
										|| question.contains("safe")
										|| question.contains("what is going on around me")
										|| question.contains("should i be careful")
										|| question.contains("am i in danger")
										|| question.contains("is it safe to explore")
										|| question.contains("are there enemies nearby")) {
									StringBuilder threatList = new StringBuilder();

									String dangerLevel;

									if (health <= 6 && hostileMobCount > 0) {
										dangerLevel = "Your health is low and hostile mobs are nearby. "
												+ "Get to safety and avoid fighting until you recover!";
									} else if (hostileMobCount >= 3) {
										dangerLevel = "There are " + hostileMobCount
												+ " hostile mobs nearby! Find shelter "
												+ "and avoid fighting until you are prepared.";
									} else if (health <= 6 || hostileMobCount > 0) {
										dangerLevel = "Stay alert. Watch your surroundings and keep your distance from hostile mobs.";
									} else {
										dangerLevel = "The area appears clear. You can continue exploring.";
									}

									String[] priorityOrder = {
											"Creeper",
											"Skeleton",
											"Zombie",
											"Enderman"
									};

									for (String mobType : priorityOrder) {
										Integer count = nearbyHostileEntities.get(mobType);

										if (count == null) {
											continue;
										}

										if (threatList.length() > 0) {
											threatList.append(", ");
										}

										String name = mobType;

										if (count > 1) {
											switch (mobType) {
												case "Creeper":
													name = "Creepers";
													break;
												case "Skeleton":
													name = "Skeletons";
													break;
												case "Zombie":
													name = "Zombies";
													break;
												case "Enderman":
													name = "Endermen";
													break;
											}
										}

										threatList.append(count)
												.append(" ")
												.append(name);
									}

									for (Map.Entry<String, Integer> entry
											: nearbyHostileEntities.entrySet()) {

										String mobType = entry.getKey();

										if (Arrays.asList(priorityOrder).contains(mobType)) {
											continue;
										}

										if (threatList.length() > 0) {
											threatList.append(", ");
										}

										int count = entry.getValue();
										String name = mobType;

										if (count > 1 && !name.equals("Sheep")) {
											name += "s";
										}

										threatList.append(count)
												.append(" ")
												.append(name);
									}

									String threatDetails = "";

									if (nearbyHostileEntities.containsKey("Creeper")) {
										threatDetails += "Creepers are nearby! Keep your distance. ";
									}
									if (nearbyHostileEntities.containsKey("Skeleton")) {
										threatDetails += "Watch out for Skeleton arrows! ";
									}
									if (nearbyHostileEntities.containsKey("Zombie")) {
										threatDetails += "Zombies are nearby! Keep your distance. ";
									}
									if (nearbyHostileEntities.containsKey("Enderman")) {
										threatDetails += "Avoid looking directly at the Enderman. ";
									}

									if (health <= 6 && hostileMobCount > 0) {
										response = "SITUATION\n"
												+ dangerLevel
												+ "\nNEARBY THREATS\n"
												+ threatList
												+ "\nRECOMMENDATION\n"
												+ "Find safety and recover! "
												+ threatDetails;

									} else if (hostileMobCount > 0) {
										response = "SITUATION\n"
												+ dangerLevel
												+ "\nNEARBY THREATS\n"
												+ threatList
												+ "\nRECOMMENDATION\n"
												+ threatDetails;

									} else if (health <= 6) {
										response = "SITUATION\n"
												+ dangerLevel
												+ "\nRECOMMENDATION\n"
												+ "Find safety and recover!";

									} else {
										response = "SITUATION\n"
												+ dangerLevel
												+ "\nHEALTH\n"
												+ "You seem to be in good shape.\n"
												+ "NEARBY THREATS\n"
												+ "No standard hostile mobs detected nearby.";
									}
								}

								else if (question.contains("time")
										|| question.contains("daytime")
										|| question.contains("night")
										|| question.contains("getting dark")
										|| question.contains("sunset")
										|| question.contains("sun setting")
										|| question.contains("dark outside")
										|| question.contains("should i find shelter")) {

									String timeStatus;

									if (approachingNight) {
										timeStatus = "Night is approaching.";
									} else if (nighttime) {
										timeStatus = "It is nighttime.";
									} else {
										timeStatus = "It is daytime.";
									}

									response = "TIME OF DAY\n"
											+ timeStatus;
								}

								else if (question.contains("hostile mobs")
										|| question.contains("threats")
										|| question.contains("hostile")
										|| question.contains("enemies")
										|| question.contains("monsters")
										|| question.contains("in danger")
										|| question.contains("safe here")
										|| question.contains("dangerous")
										|| question.contains("around me")) {

									if (nearbyHostileEntities.isEmpty() && isNight) {
										response = "It's nighttime and no standard hostile mobs "
												+ "were detected nearby. Stay alert while exploring.";
									}
									else if (nearbyHostileEntities.isEmpty()) {
										response = "I don't detect any standard hostile mobs nearby.";
									} else {
										StringBuilder threats = new StringBuilder("Nearby threats: ");

										for (Map.Entry<String, Integer> entry
												: nearbyHostileEntities.entrySet()) {

											if (threats.length() > "Nearby threats: ".length()) {
												threats.append(", ");
											}

											int count = entry.getValue();
											String name = entry.getKey();

											if (count > 1) {
												switch (name) {
													case "Enderman":
														name = "Endermen";
														break;
													case "Creeper":
														name = "Creepers";
														break;
													case "Zombie":
														name = "Zombies";
														break;
													case "Skeleton":
														name = "Skeletons";
														break;
													case "Sheep":
														name = "Sheep";
														break;
													default:
														name = name + "s";
														break;

                                                }
											}


											threats.append(count).append(" ").append(name);
										}

										response = threats.toString(); // This line was missing!

										if (nearbyHostileEntities.containsKey("Creeper")) {
											response += ". Watch out! Creepers can explode when they get close.";
										} else if (nearbyHostileEntities.containsKey("Skeleton")) {
											response += ". Watch out for Skeletons and their arrows!";
										} else if (nearbyHostileEntities.containsKey("Zombie")) {
											response += ". Stay alert—Zombies are nearby!";
										} else {
											response += ". Stay alert!";
										}
									}
								}
								else if (question.contains("inventory")
										|| question.contains("carrying")
										|| question.contains("holding")|| question.contains("my items")
										|| question.contains("what do i have")
										|| question.contains("on me")
										|| question.contains("in my bag")
										|| question.contains("show my items")
										|| question.contains("what's in my inventory")) {

									if (inventory.length() > 0) {
										response = "INVENTORY\n"
												+ "You're carrying:\n"
												+ inventory;
									} else {
										response = "INVENTORY\n"
												+ "Your inventory is empty.";
									}
								}
								else if (question.contains("health")
										|| question.contains("hurt")
										|| question.contains("hearts")
										|| question.contains("injured")
										|| question.contains("low on health")
										|| question.contains("low on hearts")
										|| question.contains("my hp")
										|| question.contains("damage"))
								{
									if (health <= 6) {
										response = "HEALTH\n"
												+ health + "/20 hearts. Your health is low!\n"
												+ "RECOMMENDATION\n"
												+ "Find safety and recover before exploring further.";
									} else if (health <= 12) {
										response = "HEALTH\n"
												+ health + "/20 hearts. Your health is getting low.\n"
												+ "RECOMMENDATION\n"
												+ "Be careful and avoid unnecessary combat.";
									} else {
										response = "HEALTH\n"
												+ health + "/20 hearts. You're in good shape!";
									}
								}
								else if (question.contains("diamonds"))
								{
									response = "Diamonds are usually found deep underground. Try mining around Y=-59!";
								}
								else if (question.contains("creepers"))
								{
									response = "Creepers are hostile mobs that explode when they get close!";
								}
								else if (question.contains("hello"))
								{
									response = "Hey! What are you working on?";
								}
								else if (question.contains("craft"))
								{
									response = "I can help with crafting recipes! Ask me about a specific item.";
								}
								else if (question.contains("what should i do next")
										|| question.contains("what should i do")
										|| question.contains("what do you recommend")) {


									if (health <= 6 && hostileMobCount > 0) {
										response = "SITUATION\n"
												+ "Your health is low and hostile mobs are nearby.\n"
												+ "RECOMMENDATION\n"
												+ "Find shelter and recover before exploring further!";

									} else if (hostileMobCount >= 3) {
										response = "SITUATION\n"
												+ "Several hostile mobs are nearby.\n"
												+ "RECOMMENDATION\n"
												+ "Move to a safer area and avoid engaging them all at once.";

									} else if (nearbyHostileEntities.containsKey("Creeper")) {
										response = "SITUATION\n"
												+ "A Creeper is nearby!\n"
												+ "RECOMMENDATION\n"
												+ "Keep your distance and move somewhere safer.";

									} else if (health <= 6) {
										response = "SITUATION\n"
												+ "Your health is low.\n"
												+ "RECOMMENDATION\n"
												+ "Find a safe place to recover before continuing.";

									} else if (hunger <= 6 && foodCount > 0) {
										response = "SITUATION\n"
												+ "Your hunger is low (" + hunger + "/20), and you have "
												+ foodCount + " food items.\n"
												+ "RECOMMENDATION\n"
												+ "Eat some food to restore your hunger!";

									} else if (hunger <= 6 && foodCount == 0) {
										response = "SITUATION\n"
												+ "Your hunger is low (" + hunger
												+ "/20), and you have no food in your inventory.\n"
												+ "RECOMMENDATION\n"
												+ "Try finding food soon!";

									} else if (foodCount == 0) {
										response = "SITUATION\n"
												+ "You have no food in your inventory.\n"
												+ "RECOMMENDATION\n"
												+ "Consider finding some for later!";

									} else if (isThundering && biome.contains("snow")) {
										response = "SITUATION\n"
												+ "There's a thunderstorm in this snowy biome!\n"
												+ "RECOMMENDATION\n"
												+ "Find shelter and avoid exposed areas.";

									} else if (isThundering) {
										response = "SITUATION\n"
												+ "There is a thunderstorm!\n"
												+ "RECOMMENDATION\n"
												+ "Find shelter and avoid staying in exposed areas.";

									} else if (isRaining) {
										response = "SITUATION\n"
												+ "It's raining!\n"
												+ "RECOMMENDATION\n"
												+ "Be careful while exploring and watch out for hostile mobs.";

									} else if (isNight) {
										response = "SITUATION\n"
												+ "It's nighttime.\n"
												+ "RECOMMENDATION\n"
												+ "Stay alert while exploring, since hostile mobs may spawn in the darkness.";

									} else {
										if (biome.contains("desert")) {
											response = "SITUATION\n"
													+ "You're in a desert!\n"
													+ "RECOMMENDATION\n"
													+ "Look for food and water sources, and watch out for hostile mobs.";

										} else if (biome.contains("forest")) {
											response = "SITUATION\n"
													+ "You're in a forest!\n"
													+ "RECOMMENDATION\n"
													+ "Gather wood and look for food before continuing your journey.";

										} else if (biome.contains("snow")) {
											response = "SITUATION\n"
													+ "You're in a snowy biome!\n"
													+ "RECOMMENDATION\n"
													+ "Watch your footing and prepare for nighttime.";

										} else {
											response = "SITUATION\n"
													+ "It's daytime and no standard hostile mobs detected nearby.\n"
													+ "RECOMMENDATION\n"
													+ "You can continue exploring, but stay aware of your surroundings.";
										}
									}
								}
								else if (question.contains("help") || question.contains("what can you do")) {
									showHelp = true;
									context.getSource().sendSuccess(
											() -> Component.literal("===== AI ASSISTANT HELP ====="),
											false
									);

									context.getSource().sendSuccess(
											() -> Component.literal("--- PLAYER ---"),
											false
									);
									context.getSource().sendSuccess(
											() -> Component.literal("/ask what is my situation"),
											false
									);
									context.getSource().sendSuccess(
											() -> Component.literal("/ask what is my context"),
											false
									);
									context.getSource().sendSuccess(
											() -> Component.literal("/ask what is my status"),
											false
									);
									context.getSource().sendSuccess(
											() -> Component.literal("/ask how is my health"),
											false
									);
									context.getSource().sendSuccess(
											() -> Component.literal("/ask how hungry am I"),
											false
									);
									context.getSource().sendSuccess(
											() -> Component.literal("/ask where am I"),
											false
									);

									context.getSource().sendSuccess(
											() -> Component.literal("--- ENVIRONMENT ---"),
											false
									);
									context.getSource().sendSuccess(
											() -> Component.literal("/ask what biome am I in"),
											false
									);
									context.getSource().sendSuccess(
											() -> Component.literal("/ask what is the weather"),
											false
									);
									context.getSource().sendSuccess(
											() -> Component.literal("/ask what time is it"),
											false
									);

									context.getSource().sendSuccess(
											() -> Component.literal("--- SURROUNDINGS ---"),
											false
									);
									context.getSource().sendSuccess(
											() -> Component.literal("/ask what hostile mobs are nearby"),
											false
									);
									context.getSource().sendSuccess(
											() -> Component.literal("/ask what animals are nearby"),
											false
									);
									context.getSource().sendSuccess(
											() -> Component.literal("/ask are there villagers nearby"),
											false
									);

									context.getSource().sendSuccess(
											() -> Component.literal("--- INVENTORY AND EQUIPMENT ---"),
											false
									);
									context.getSource().sendSuccess(
											() -> Component.literal("/ask what am I carrying"),
											false
									);
									context.getSource().sendSuccess(
											() -> Component.literal("/ask what equipment am I using"),
											false
									);

									context.getSource().sendSuccess(
											() -> Component.literal("/ask what should I do next"),
											false
									);
									context.getSource().sendSuccess(
											() -> Component.literal("--- GAME MECHANICS ---"),
											false
									);
									context.getSource().sendSuccess(
											() -> Component.literal("/ask where can I find diamonds"),
											false
									);
									context.getSource().sendSuccess(
											() -> Component.literal("/ask what are creepers"),
											false
									);
									context.getSource().sendSuccess(
											() -> Component.literal("/ask I need to craft something"),
											false
									);
									context.getSource().sendSuccess(
											() -> Component.literal("--- HELLO AI ---"),
											false
									);
									context.getSource().sendSuccess(
											() -> Component.literal("/ask hello"),
											false
									);
								}
								else if (question.contains("status")
										|| question.contains("summarize my situation")) {

									String healthStatus = health <= 6
											? "Health is low."
											: "Health is looking good.";

									String hungerStatus = hunger <= 6
											? "Hunger is low."
											: "Hunger is okay.";

									String mobStatus = hostileMobCount > 0
											? hostileMobCount + " hostile mobs nearby."
											: "No standard hostile mobs detected nearby.";

									String timeStatus = isNight
											? "It is nighttime."
											: "It is daytime.";

									String inventoryStatus = foodCount > 0
											? "You have food in your inventory."
											: "You have no food in your inventory.";

									response = "PLAYER STATUS\n"
											+ healthStatus + " " + hungerStatus
											+ "\nENVIRONMENT\n"
											+ mobStatus + " " + timeStatus + " " + weatherStatus
											+ "\nINVENTORY\n"
											+ inventoryStatus
											+ "\nRECOMMENDATIONS\n"
											+ (advice.isEmpty() ? "No immediate recommendations." : advice);
								}
								else
								{
									response = "I'm not sure how to answer that yet! Try asking about your health, inventory, surroundings, equipment, weather, or current situation. Type /ask help to see what I can do.";
								}
								if (showContext)
								{
									Map<String, Integer> nearbyEntities = new HashMap<>();

									for (Entity entity : player.level().getEntities(
											player, player.getBoundingBox().inflate(10))) {

										String name = entity.getName().getString();

										nearbyEntities.put(
												name,
												nearbyEntities.getOrDefault(name, 0) + 1
										);
									}



									StringBuilder nearbySummary = new StringBuilder();

									for (Map.Entry<String, Integer> entry : nearbyEntities.entrySet()) {

										int count = entry.getValue();
										String name = entry.getKey();

										if (count != 1)
										{
											if (name.equals("Enderman"))
											{
												name = "Endermen";
											}
											else if (!name.equals("Sheep"))
											{
												name += "s";
											}
										}

										if (nearbySummary.length() > 0) {
											nearbySummary.append(", ");
										}

										nearbySummary.append(count)
												.append(" ")
												.append(name);

									}

									if (nearbySummary.length() == 0) {
										nearbySummary.append("No nearby entities");
									}

									nearbySummary.append(" | Hostile mobs: ")
											.append(hostileMobCount);

									String finalNearbySummary = nearbySummary.toString();

									context.getSource().sendSuccess(
											() -> Component.literal("Position: X=" + x + ", Y=" + y + ", Z=" + z),
											false
									);

									context.getSource().sendSuccess(
											() -> Component.literal("Health: " + health + "/20"),
											false
									);

									context.getSource().sendSuccess(
											() -> Component.literal("Biome: " + biome.substring(0,1).toUpperCase() + biome.substring(1,biome.length())),
											false
									);

									context.getSource().sendSuccess(
											() -> Component.literal("Inventory: " + inventory),
											false
									);

									context.getSource().sendSuccess(
											() -> Component.literal("Nearby: " + finalNearbySummary),
											false
									);
								}
								else if (!showHelp)
								{
									String finalResponse = response;
									context.getSource().sendSuccess(
											() -> Component.literal(finalResponse),
											false
									);
								}


								return 1;
							}))); // Command that asks AI a question
			dispatcher.register(Commands.literal("whatDoYouDo?")
					.executes(context -> {
						context.getSource().sendSuccess(() -> Component.literal("I answer questions and help you in Minecraft!"), false);
						return 1;
					})); // Command that asks what the AI does
		});

	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
