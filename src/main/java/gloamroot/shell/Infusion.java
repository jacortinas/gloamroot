package gloamroot.shell;

import java.util.Optional;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jspecify.annotations.Nullable;

import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategories;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What a pool turns something into, and for how much mana. Each is a file in a data pack.
 *
 * @param under the blocks it needs beneath the pool, or empty if any pool will do
 */
public record Infusion(Ingredient ingredient, ItemStackTemplate result, int mana, Optional<HolderSet<Block>> under)
		implements Recipe<Infusion.Place> {
	/** @param under what is beneath the pool, or null to ask only what any pool does */
	public record Place(ItemStack item, @Nullable BlockState under) implements RecipeInput {
		@Override
		public ItemStack getItem(int slot) {
			return item;
		}

		@Override
		public int size() {
			return 1;
		}
	}

	public static final RecipeType<Infusion> TYPE = new RecipeType<>() {
		@Override
		public String toString() {
			return "gloamroot:infusion";
		}
	};

	private static final MapCodec<Infusion> CODEC = RecordCodecBuilder.mapCodec(fields -> fields.group(
			Ingredient.CODEC.fieldOf("ingredient").forGetter(Infusion::ingredient),
			ItemStackTemplate.CODEC.fieldOf("result").forGetter(Infusion::result),
			ExtraCodecs.POSITIVE_INT.fieldOf("mana").forGetter(Infusion::mana),
			RegistryCodecs.holderSet(Registries.BLOCK).optionalFieldOf("under").forGetter(Infusion::under)
	).apply(fields, Infusion::new));

	public static final RecipeSerializer<Infusion> SERIALIZER =
			new RecipeSerializer<>(CODEC, ByteBufCodecs.fromCodecWithRegistries(CODEC.codec()));

	@Override
	public boolean matches(Place place, Level level) {
		return ingredient.test(place.item())
				&& under.map(blocks -> place.under() != null && place.under().is(blocks)).orElse(place.under() == null);
	}

	@Override
	public ItemStack assemble(Place place) {
		return result.create();
	}

	/** Keeps it out of the recipe book, where there is nothing to unlock. */
	@Override
	public boolean isSpecial() {
		return true;
	}

	@Override
	public boolean showNotification() {
		return false;
	}

	@Override
	public String group() {
		return "";
	}

	@Override
	public PlacementInfo placementInfo() {
		return PlacementInfo.NOT_PLACEABLE;
	}

	@Override
	public RecipeBookCategory recipeBookCategory() {
		return RecipeBookCategories.CRAFTING_MISC;
	}

	@Override
	public RecipeSerializer<Infusion> getSerializer() {
		return SERIALIZER;
	}

	@Override
	public RecipeType<Infusion> getType() {
		return TYPE;
	}
}
