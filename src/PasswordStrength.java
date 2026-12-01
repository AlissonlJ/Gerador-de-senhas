/**
 * Classificação visual da entropia estimada pelo gerador.
 *
 * Faixas convencionais do aplicativo (não são certificação nem previsão de
 * tempo de quebra): <40 bits = Fraca; 40-<60 = Média; 60-<80 = Forte;
 * >=80 = Muito forte.
 *
 * A classificação descreve apenas o espaço de busca estimado para geração
 * aleatória uniforme. Não modela senhas escolhidas por pessoas, vazamentos,
 * reutilização, malware, nem a velocidade de um ataque offline. A segurança
 * real também depende do serviço e do algoritmo de hash (preferencialmente
 * Argon2id ou outro hash de senha lento e salgado; não MD5/NTLM).
 */
public final class PasswordStrength {
    private PasswordStrength() {}

    public static String label(double bits) {
        if (bits < 40) return "Fraca";
        if (bits < 60) return "Média";
        if (bits < 80) return "Forte";
        return "Muito forte";
    }

    public static int level(double bits) {
        if (bits < 40) return 1;
        if (bits < 60) return 2;
        if (bits < 80) return 3;
        return 4;
    }
}
