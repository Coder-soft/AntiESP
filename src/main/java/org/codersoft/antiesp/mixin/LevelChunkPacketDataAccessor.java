package org.codersoft.antiesp.mixin;

import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(ClientboundLevelChunkPacketData.class)
public interface LevelChunkPacketDataAccessor {
	@Accessor("buffer")
	byte[] antiesp$getBuffer();

	@Mutable
	@Accessor("buffer")
	void antiesp$setBuffer(byte[] buffer);

	@Accessor("blockEntitiesData")
	List<?> antiesp$getBlockEntitiesData();

	@Mutable
	@Accessor("blockEntitiesData")
	void antiesp$setBlockEntitiesData(List<?> blockEntitiesData);
}
