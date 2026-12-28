package dev.texturestyles;

import dev.texturestyles.mixin.GameRendererAccessor;
import dev.texturestyles.mixin.GuiRendererInvoker;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.AtlasManager;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.server.packs.resources.SimpleReloadInstance;
import net.minecraft.util.Unit;
import net.minecraft.util.Util;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * Loads only models and item pictures again, in the background and without the loading screen of the game.
 * Everything is exchanged in one moment, so that a new picture is never seen on an old model.
 */
public final class QuietReload {
	private static boolean wanted;
	private static Job job;
	/** Only set while the game runs a step of our own reload. */
	private static Job active;
	/** Counts the normal reloads of the game. */
	private static int normal;
	/** Targets to be painted when the new models are there. */
	private static final Set<Target> waiting = new LinkedHashSet<>();

	private QuietReload() {}

	/** t gets its new look together with the models. May be null. */
	static void request(Target t) {
		if (t != null) waiting.add(t);
		wanted = true;
	}

	/** The colors of t have changed. Pictures that are being loaded at the moment may still have the old ones. */
	static void painted(Target t) {
		if (job != null) waiting.add(t);
	}

	/** Called when the game loads everything itself. */
	public static void normalReload() {
		normal++;
	}

	/** True until all changes can be seen. */
	public static boolean busy() {
		return wanted || job != null || UiScreen.closing();
	}

	static void tick(Minecraft mc) {
		if (!wanted || job != null || mc.getOverlay() != null) return;
		wanted = false;
		try {
			start(mc);
		} catch (RuntimeException e) {
			failed(mc, e);
		}
	}

	private static void start(Minecraft mc) {
		ReloadableResourceManager manager = (ReloadableResourceManager) mc.getResourceManager();
		List<PackResources> packs = new ArrayList<>(manager.listPacks().filter(p -> !(p instanceof JarModels)).toList());
		JarModels models = JarModels.create(packs);
		if (models != null) packs.add(models);
		// The old one must not be closed, because the packs are the same.
		MultiPackResourceManager resources = new MultiPackResourceManager(PackType.CLIENT_RESOURCES, packs);
		manager.resources = resources;
		Job j = job = new Job(mc.getAtlasManager(), JarModels.blockPicturesChanged());
		Executor main = task -> mc.execute(() -> {
			active = j;
			try {
				task.run();
			} finally {
				active = null;
			}
		});
		SimpleReloadInstance.of(resources, List.of(j, mc.getModelManager()), Util.backgroundExecutor(), main, CompletableFuture.completedFuture(Unit.INSTANCE)).done()
			.whenComplete((v, e) -> mc.execute(() -> {
				job = null;
				if (e != null) failed(mc, e);
			}));
	}

	private static void failed(Minecraft mc, Throwable e) {
		TextureStyles.LOG.warn("Could not exchange the models quietly, loading everything", e);
		job = null;
		for (Target t : waiting) TextureSwapper.apply(t);
		waiting.clear();
		mc.reloadResourcePacks();
	}

	/** Called right before the game takes over new models. Returns true if they are already outdated. */
	public static boolean beforeModels() {
		Job j = active;
		if (j == null) return false;
		if (j.started != normal) wanted = true;
		if (wanted) {
			j.discard();
			return true;
		}
		j.upload();
		return false;
	}

	/** Called right after the game has taken over new models. */
	public static void afterModels() {
		Job j = active;
		if (j == null) return;
		Set<Identifier> blocks = JarModels.applied();
		for (Target t : List.copyOf(waiting)) TextureSwapper.apply(t);
		waiting.clear();
		Minecraft mc = Minecraft.getInstance();
		((GuiRendererInvoker) ((GameRendererAccessor) mc.gameRenderer).texturestyles$guiRenderer()).texturestyles$invalidateItems();
		if (mc.level == null) return;
		if (j.moved) mc.levelRenderer.allChanged();
		else if (!blocks.isEmpty()) rebuild(mc, blocks);
	}

	/** Only the parts of the world that contain these blocks. The old look stays until the new one is ready. */
	static void rebuild(Minecraft mc, Set<Identifier> blocks) {
		int r = mc.options.getEffectiveRenderDistance() + 1, px = mc.gameRenderer.getMainCamera().blockPosition().getX() >> 4, pz = mc.gameRenderer.getMainCamera().blockPosition().getZ() >> 4;
		for (int x = px - r; x <= px + r; x++) {
			for (int z = pz - r; z <= pz + r; z++) {
				if (!(mc.level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) instanceof LevelChunk chunk)) continue;
				LevelChunkSection[] sections = chunk.getSections();
				for (int i = 0; i < sections.length; i++) {
					if (sections[i].hasOnlyAir() || !sections[i].maybeHas(s -> blocks.contains(BuiltInRegistries.BLOCK.getKey(s.getBlock())))) continue;
					mc.levelRenderer.setSectionDirty(x, chunk.getSectionYFromSectionIndex(i), z);
				}
			}
		}
	}

	/** Takes the place of the atlas manager: loads the item pictures, and those of the blocks only if there are new ones. */
	private static final class Job implements PreparableReloadListener {
		private final int started = normal;
		private final AtlasManager manager;
		private final Set<Identifier> load;
		private AtlasManager.PendingStitchResults results;
		private final List<AtlasManager.PendingStitch> stitches = new ArrayList<>();
		/** True if block pictures have another place now, so that the whole world must be built again. */
		private boolean moved;

		Job(AtlasManager manager, boolean blocks) {
			this.manager = manager;
			load = blocks ? Set.of(AtlasIds.ITEMS, AtlasIds.BLOCKS) : Set.of(AtlasIds.ITEMS);
		}

		@Override
		public void prepareSharedState(SharedState state) {
			Map<Identifier, CompletableFuture<SpriteLoader.Preparations>> all = new HashMap<>();
			List<CompletableFuture<?>> ready = new ArrayList<>();
			manager.atlasById.forEach((id, entry) -> {
				if (!load.contains(id)) {
					all.put(id, CompletableFuture.completedFuture(present(entry.atlas())));
					return;
				}
				CompletableFuture<SpriteLoader.Preparations> f = new CompletableFuture<>();
				all.put(id, f);
				stitches.add(new AtlasManager.PendingStitch(entry, f));
				ready.add(f.thenCompose(SpriteLoader.Preparations::readyForUpload));
			});
			results = new AtlasManager.PendingStitchResults(stitches, all, CompletableFuture.allOf(ready.toArray(CompletableFuture[]::new)));
			state.set(AtlasManager.PENDING_STITCH, results);
		}

		private static SpriteLoader.Preparations present(TextureAtlas a) {
			return new SpriteLoader.Preparations(a.width, a.height, a.maxMipLevel, a.missingSprite, a.texturesByName, CompletableFuture.completedFuture(null));
		}

		@Override
		public CompletableFuture<Void> reload(SharedState state, Executor background, PreparationBarrier barrier, Executor main) {
			List<CompletableFuture<?>> ready = new ArrayList<>();
			for (AtlasManager.PendingStitch p : stitches) {
				p.entry().scheduleLoad(state.resourceManager(), background, manager.maxMipmapLevels).whenComplete((v, e) -> {
					if (e != null) p.preparations().completeExceptionally(e);
					else p.preparations().complete(v);
				});
				ready.add(p.preparations().thenCompose(SpriteLoader.Preparations::readyForUpload));
			}
			// Not uploaded here but together with the models.
			return CompletableFuture.allOf(ready.toArray(CompletableFuture[]::new)).thenCompose(barrier::wait).thenAccept(v -> {});
		}

		private void upload() {
			TextureAtlas blocks = manager.getAtlasOrThrow(AtlasIds.BLOCKS);
			Map<Identifier, TextureAtlasSprite> before = blocks.texturesByName;
			int w = blocks.width, h = blocks.height;
			Map<SpriteId, TextureAtlasSprite> fresh = results.joinAndUpload(), all = new HashMap<>(manager.spriteLookup);
			Set<Identifier> replaced = new java.util.HashSet<>();
			for (AtlasManager.PendingStitch p : stitches) replaced.add(p.entry().atlas().location());
			all.keySet().removeIf(m -> replaced.contains(m.atlasLocation()));
			all.putAll(fresh);
			manager.spriteLookup = all;
			if (!load.contains(AtlasIds.BLOCKS)) return;
			moved = blocks.width != w || blocks.height != h;
			for (var e : before.entrySet()) {
				if (moved) break;
				TextureAtlasSprite now = blocks.texturesByName.get(e.getKey());
				moved = now != null && (now.getX() != e.getValue().getX() || now.getY() != e.getValue().getY());
			}
		}

		private void discard() {
			for (AtlasManager.PendingStitch p : stitches) p.preparations().join().regions().values().forEach(s -> s.contents().close());
		}
	}
}
