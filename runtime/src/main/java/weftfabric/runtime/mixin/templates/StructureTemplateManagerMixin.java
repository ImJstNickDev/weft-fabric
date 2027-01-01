/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.templates;

import java.util.Map;
import java.util.Optional;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.templates.TemplateReader;
import weftfabric.runtime.templates.TemplateShelf;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

@Mixin(StructureTemplateManager.class)
abstract class StructureTemplateManagerMixin implements TemplateShelf {
	@Shadow
	@Final
	private Map<ResourceLocation, Optional<StructureTemplate>> structureRepository;

	@Unique
	private final TemplateReader weft$reader = new TemplateReader(this);

	@Shadow
	private Optional<StructureTemplate> tryLoad(ResourceLocation name) {
		throw new AssertionError();
	}

	@Override
	public @Nullable Optional<StructureTemplate> weft$kept(ResourceLocation name) {
		return structureRepository.get(name);
	}

	@Override
	public Optional<StructureTemplate> weft$read(ResourceLocation name) {
		return tryLoad(name);
	}

	@Override
	public void weft$keep(ResourceLocation name, Optional<StructureTemplate> template) {
		structureRepository.putIfAbsent(name, template);
	}

	@Override
	public TemplateReader weft$reader() {
		return weft$reader;
	}

	@ModifyVariable(method = "readStructure(Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplate;", at = @At("HEAD"), argsOnly = true)
	private CompoundTag weft$onlyWhatIsNeeded(CompoundTag saved) {
		return TemplateReader.content(saved);
	}

	@WrapMethod(method = "onResourceManagerReload")
	private void weft$forgetAll(ResourceManager resources, Operation<Void> original) {
		weft$reader.forgetAll(() -> original.call(resources));
	}

	@Inject(method = "remove", at = @At("HEAD"))
	private void weft$forget(ResourceLocation name, CallbackInfo info) {
		weft$reader.forget(name);
	}
}
