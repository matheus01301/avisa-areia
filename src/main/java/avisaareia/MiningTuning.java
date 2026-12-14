package avisaareia;

/** Parâmetros da passada, separados para permitir comparações com o mesmo controlador. */
record MiningTuning(String name, float width, double periodSeconds, float weaveDegrees, float pitchAmplitude, float maxPitch) {
	static final MiningTuning BASELINE = new MiningTuning("baseline", 42, 1.8);
	static final MiningTuning DEFAULT = new MiningTuning("vertical", 42, 1.8, 0, 16, 65);

	MiningTuning(String name, float width, double periodSeconds) {
		this(name, width, periodSeconds, 0);
	}

	MiningTuning(String name, float width, double periodSeconds, float weaveDegrees) {
		this(name, width, periodSeconds, weaveDegrees, 8, 50);
	}

	MiningTuning {
		if (width < 10 || width > 60 || periodSeconds < 0.8 || periodSeconds > 3 || weaveDegrees < 0 || weaveDegrees > 25
			|| pitchAmplitude < 0 || pitchAmplitude > 20 || maxPitch < 45 || maxPitch > 65) {
			throw new IllegalArgumentException("Parâmetros da passada fora do intervalo permitido");
		}
	}
}
