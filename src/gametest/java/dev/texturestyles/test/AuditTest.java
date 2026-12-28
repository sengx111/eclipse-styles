package dev.texturestyles.test;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.util.List;
import java.util.TreeSet;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

/** Loads every game class that this mod changes and tells which changes do not fit. Only with TEXTURE_STYLES_AUDIT. */
public class AuditTest implements PreLaunchEntrypoint {
	@Override
	public void onPreLaunch() {
		if (System.getenv("TEXTURE_STYLES_AUDIT") == null) return;
		ClassLoader loader = AuditTest.class.getClassLoader();
		TreeSet<String> targets = new TreeSet<>();
		int bad = 0;
		try (var in = loader.getResourceAsStream("texturestyles.mixins.json")) {
			for (var name : JsonParser.parseReader(new InputStreamReader(in)).getAsJsonObject().getAsJsonArray("client")) {
				ClassNode node = new ClassNode();
				try (var c = loader.getResourceAsStream("dev/texturestyles/mixin/" + name.getAsString() + ".class")) {
					new ClassReader(c).accept(node, ClassReader.SKIP_CODE);
				}
				for (AnnotationNode a : node.invisibleAnnotations) {
					if (!a.desc.endsWith("/Mixin;")) continue;
					for (int i = 0; i < a.values.size(); i += 2) if (a.values.get(i + 1) instanceof List<?> l) for (Object o : l) targets.add(o instanceof Type t ? t.getClassName() : o.toString());
				}
			}
		} catch (Exception e) {
			System.out.println("AUDIT broken " + e);
		}
		for (String target : targets) {
			if (target.contains("skyboxify")) continue;
			try {
				Class.forName(target, false, loader);
			} catch (Throwable e) {
				bad++;
				StringBuilder s = new StringBuilder();
				for (Throwable c = e; c != null; c = c.getCause()) s.append(" <- ").append(c.getMessage());
				System.out.println("AUDIT " + target + s.toString().replace('\n', ' '));
			}
		}
		System.out.println("AUDIT done, classes: " + targets.size() + ", bad: " + bad);
		System.out.flush();
		Runtime.getRuntime().halt(0);
	}
}