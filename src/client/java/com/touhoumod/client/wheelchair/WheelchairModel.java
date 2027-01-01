package com.touhoumod.client.wheelchair;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.touhoumod.TouhouMod;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * 르무엔 휠체어의 3D 모델. {@code assets/touhoumod/wheelchair/}의 OBJ(삼각형 + 법선)와 조립 정보(wheelchair.json)를 읽는다.
 * 좌표는 발밑 바닥이 원점, 위가 +y, 앞이 +z (블록). 재질 이름의 숫자가 밝기다 (white_86 = 86%).
 */
public final class WheelchairModel {
	/**
	 * 부품 하나의 삼각형들: 꼭짓점마다 위치 3, 법선 3, 밝기 1.
	 */
	public record Mesh(float[] vertices) {
		public static final int STRIDE = 7;

		public int vertexCount() {
			return vertices.length / STRIDE;
		}
	}

	/** 굴러가는 부품의 자리. */
	public record Wheel(Mesh mesh, Vector3f position, float tiltRadians, double radius) {
		/** 놓기 → 기울이기 → 굴리기. spin = 굴러간 각도 (라디안, +면 앞으로). */
		public Matrix4f transform(Matrix4f base, double spin) {
			return new Matrix4f(base).translate(position).rotateZ(tiltRadians)
					.rotateX((float) (spin % (Math.PI * 2.0)));
		}
	}

	private static final String FOLDER = "wheelchair/";

	private static WheelchairModel loaded;
	private static boolean failed;

	private final Mesh body;
	/** 큰 바퀴 둘, 앞 작은 바퀴. */
	private final List<Wheel> wheels;

	private WheelchairModel(Mesh body, List<Wheel> wheels) {
		this.body = body;
		this.wheels = List.copyOf(wheels);
	}

	public Mesh body() {
		return body;
	}

	public List<Wheel> wheels() {
		return wheels;
	}

	/** 처음 쓸 때 한 번만 읽는다. 읽지 못하면 null (휠체어만 안 보인다). */
	public static WheelchairModel get() {
		if (loaded == null && !failed) {
			try {
				loaded = load();
			} catch (IOException | RuntimeException e) {
				failed = true;
				TouhouMod.LOGGER.error("휠체어 모델을 읽지 못함", e);
			}
		}
		return loaded;
	}

	private static WheelchairModel load() throws IOException {
		JsonObject json;
		try (BufferedReader reader = open("wheelchair.json")) {
			json = JsonParser.parseReader(reader).getAsJsonObject();
		}
		List<Wheel> wheels = new ArrayList<>();
		for (var element : json.getAsJsonArray("wheels")) {
			wheels.add(wheel(element.getAsJsonObject()));
		}
		wheels.add(wheel(json.getAsJsonObject("caster")));
		return new WheelchairModel(mesh("body"), wheels);
	}

	private static Wheel wheel(JsonObject json) throws IOException {
		JsonArray at = json.getAsJsonArray("position");
		double tilt = json.has("tilt_z_degrees") ? json.get("tilt_z_degrees").getAsDouble() : 0.0;
		return new Wheel(mesh(json.get("model").getAsString()),
				new Vector3f(at.get(0).getAsFloat(), at.get(1).getAsFloat(), at.get(2).getAsFloat()),
				(float) Math.toRadians(tilt), json.get("radius").getAsDouble());
	}

	private static BufferedReader open(String file) throws IOException {
		Identifier id = TouhouMod.id(FOLDER + file);
		return Minecraft.getInstance().getResourceManager().openAsReader(id);
	}

	private static Mesh mesh(String name) throws IOException {
		List<float[]> positions = new ArrayList<>();
		List<float[]> normals = new ArrayList<>();
		List<float[]> corners = new ArrayList<>();
		float brightness = 1f;
		try (BufferedReader reader = open(name + ".obj")) {
			String line;
			while ((line = reader.readLine()) != null) {
				String[] p = line.trim().split("\\s+");
				switch (p[0]) {
					case "v" -> positions.add(vector(p));
					case "vn" -> normals.add(vector(p));
					case "usemtl" -> brightness = Integer.parseInt(p[1].substring(p[1].lastIndexOf('_') + 1)) / 100f;
					case "f" -> {
						for (int i = 1; i <= 3; i++) {
							String[] index = p[i].split("/");
							float[] v = positions.get(Integer.parseInt(index[0]) - 1);
							float[] n = normals.get(Integer.parseInt(index[2]) - 1);
							corners.add(new float[] {v[0], v[1], v[2], n[0], n[1], n[2], brightness});
						}
					}
					default -> {
						// 이름, 부드러움 표시 등은 쓰지 않는다
					}
				}
			}
		}
		float[] vertices = new float[corners.size() * Mesh.STRIDE];
		for (int i = 0; i < corners.size(); i++) {
			System.arraycopy(corners.get(i), 0, vertices, i * Mesh.STRIDE, Mesh.STRIDE);
		}
		return new Mesh(vertices);
	}

	private static float[] vector(String[] p) {
		return new float[] {Float.parseFloat(p[1]), Float.parseFloat(p[2]), Float.parseFloat(p[3])};
	}
}
