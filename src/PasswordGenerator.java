import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;

/**
 * Responsável apenas pela geração de senhas e pela estimativa da entropia
 * do processo aleatório. Não depende da interface gráfica.
 */
public final class PasswordGenerator {
    public static final int MIN_LENGTH = 8;
    public static final int MAX_LENGTH = 64;
    public static final int MIN_WORDS = 6;
    public static final int MAX_WORDS = 10;
    /** Limite das frases de senha, bem acima do pior caso de 10 palavras (102 caracteres). */
    public static final int MAX_PASSPHRASE_LENGTH = 128;

    private static final SecureRandom RANDOM = new SecureRandom();

    private static final String UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final String LOWER = "abcdefghijklmnopqrstuvwxyz";
    private static final String NUMBERS = "0123456789";
    private static final String SYMBOLS = "!@#$%^&*()_+-=[]{}|;:,.<>?";
    private static final String AMBIGUOUS = "1lI0Oo";

    private static final int WORDLIST_SIZE = 7776;
    private static final String WORDLIST_RESOURCE = "/eff_large_wordlist.txt";
    private static List<String> wordList; // carregada só quando o modo frase é usado

    /**
     * Devolve a lista EFF Large (7.776 palavras únicas), carregando-a na primeira
     * chamada. O arquivo é lido do classpath: fica junto das classes ou dentro do .jar,
     * independentemente da pasta de onde o programa foi executado.
     * Falhas viram GenerationException, então a interface mostra a mensagem e o
     * modo aleatório continua funcionando.
     */
    private static synchronized List<String> words() throws GenerationException {
        if (wordList == null) wordList = loadWordList();
        return wordList;
    }

    private static List<String> loadWordList() throws GenerationException {
        List<String> normalized = new ArrayList<>(WORDLIST_SIZE);
        try (InputStream in = PasswordGenerator.class.getResourceAsStream(WORDLIST_RESOURCE)) {
            if (in == null) {
                throw new GenerationException("A lista de palavras (" + WORDLIST_RESOURCE.substring(1)
                    + ") não foi encontrada. Coloque o arquivo junto das classes do programa ou dentro do .jar.");
            }
            // O decodificador estrito faz bytes inválidos em UTF-8 virarem erro, em vez de caracteres trocados.
            BufferedReader reader = new BufferedReader(
                new InputStreamReader(in, StandardCharsets.UTF_8.newDecoder()));
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.replace("\uFEFF", "").trim();
                if (trimmed.isEmpty()) continue;
                // O arquivo oficial EFF traz o código de cinco dados antes da palavra.
                String[] fields = trimmed.split("\\s+");
                normalized.add(fields[fields.length - 1].toLowerCase(Locale.ROOT));
            }
        } catch (IOException ex) {
            throw new GenerationException("Não foi possível ler a lista de palavras.");
        }
        // A conta de entropia depende destas duas condições.
        if (normalized.size() != WORDLIST_SIZE) {
            throw new GenerationException("A lista de palavras deve ter exatamente " + WORDLIST_SIZE
                + " palavras; foram encontradas " + normalized.size() + ".");
        }
        if (new HashSet<>(normalized).size() != normalized.size()) {
            throw new GenerationException("A lista de palavras contém palavras duplicadas.");
        }
        return Collections.unmodifiableList(normalized);
    }

    public static final class Result {
        private final String password;
        private final double estimatedBits;

        Result(String password, double estimatedBits) {
            this.password = password;
            this.estimatedBits = estimatedBits;
        }

        public String getPassword() { return password; }
        public double getEstimatedBits() { return estimatedBits; }
    }

    public static final class Options {
        public int length = 16;
        public boolean uppercase = true, lowercase = true, numbers = true, symbols = true;
        public boolean removeAmbiguous = false;
        public String excludedCharacters = "";
        public List<String> customTokens = Collections.emptyList();
        public boolean splitCustomTokens = false;

        public boolean exactCounts = false;
        public int uppercaseCount = 4, lowercaseCount = 8, numberCount = 2, symbolCount = 2;

        public boolean passphrase = false;
        public int wordCount = MIN_WORDS;
        public boolean capitalizeWords = false;
        public boolean appendTwoDigitNumber = true;
        public String separator = "-";
    }

    public static final class GenerationException extends Exception {
        public GenerationException(String message) { super(message); }
    }

    public Result generate(Options options) throws GenerationException {
        if (options == null) throw new GenerationException("As opções de geração não foram informadas.");
        return options.passphrase ? generatePassphrase(options) : generateRandom(options);
    }

    private Result generateRandom(Options o) throws GenerationException {
        List<String> tokens = prepareTokens(o);
        int fixedLength = tokens.stream().mapToInt(String::length).sum();

        String[] source = {UPPER, LOWER, NUMBERS, SYMBOLS};
        boolean[] selected = {o.uppercase, o.lowercase, o.numbers, o.symbols};
        List<String> pools = new ArrayList<>();

        if (o.exactCounts) {
            int[] counts = {o.uppercaseCount, o.lowercaseCount, o.numberCount, o.symbolCount};
            List<String> chars = new ArrayList<>();
            double bits = 0;
            for (int i = 0; i < counts.length; i++) {
                int count = counts[i];
                if (count < 0) throw new GenerationException("As quantidades não podem ser negativas.");
                if (count == 0) continue;
                String pool = clean(source[i], o);
                if (pool.isEmpty()) throw new GenerationException("Um tipo solicitado ficou sem caracteres disponíveis após as exclusões.");
                for (int j = 0; j < count; j++) chars.add(randomChar(pool));
                bits += count * log2(pool.length());
            }
            int total = chars.size() + fixedLength;
            validateLength(total);
            if (chars.isEmpty()) throw new GenerationException("Defina pelo menos um caractere aleatório.");
            chars.addAll(tokens);
            Collections.shuffle(chars, RANDOM);
            return new Result(String.join("", chars), bits);
        }

        for (int i = 0; i < source.length; i++) {
            if (!selected[i]) continue;
            String pool = clean(source[i], o);
            if (!pool.isEmpty()) pools.add(pool);
        }

        if (pools.isEmpty()) {
            throw new GenerationException("Selecione ao menos um tipo de caractere com caracteres disponíveis.");
        }

        int randomLength = o.length - fixedLength;
        if (randomLength < 0) {
            throw new GenerationException("As palavras personalizadas excedem o comprimento escolhido.");
        }
        if (randomLength == 0) {
            throw new GenerationException("Não há espaço para caracteres aleatórios. Aumente o comprimento.");
        }
        validateLength(o.length);

        String all = String.join("", pools);
        List<String> chars = new ArrayList<>();
        double bits = 0;

        // Garante um caractere de cada grupo quando há posições suficientes.
        if (randomLength >= pools.size()) {
            for (String pool : pools) {
                chars.add(randomChar(pool));
                bits += log2(pool.length());
            }
            int remaining = randomLength - pools.size();
            for (int i = 0; i < remaining; i++) chars.add(randomChar(all));
            bits += remaining * log2(all.length());
        } else {
            for (int i = 0; i < randomLength; i++) chars.add(randomChar(all));
            bits = randomLength * log2(all.length());
        }

        chars.addAll(tokens);
        Collections.shuffle(chars, RANDOM);
        return new Result(String.join("", chars), bits);
    }

    private Result generatePassphrase(Options o) throws GenerationException {
        if (o.wordCount < MIN_WORDS || o.wordCount > MAX_WORDS) {
            throw new GenerationException("A frase deve conter entre " + MIN_WORDS + " e " + MAX_WORDS
                + " palavras da lista EFF.");
        }
        List<String> words = words();
        List<String> custom = prepareTokens(o);
        String separator = (o.separator == null || o.separator.isEmpty()) ? "-" : o.separator;

        // O limite é conferido contra o PIOR CASO, que depende só das opções e não do sorteio.
        // Conferir o tamanho real faria o erro aparecer de forma aleatória; e sortear de novo
        // até caber descartaria resultados longos, enviesando a escolha e reduzindo a entropia.
        int longestWord = 0;
        for (String w : words) longestWord = Math.max(longestWord, w.length());
        int customLength = custom.stream().mapToInt(String::length).sum();
        int parts = o.wordCount + custom.size();
        int worstCase = o.wordCount * longestWord + customLength + (parts - 1) * separator.length()
            + (o.appendTwoDigitNumber ? separator.length() + 2 : 0);
        if (worstCase > MAX_PASSPHRASE_LENGTH) {
            throw new GenerationException("Com estas opções a frase pode passar de " + MAX_PASSPHRASE_LENGTH
                + " caracteres. Reduza as palavras ou as palavras personalizadas.");
        }

        List<String> pieces = new ArrayList<>();
        for (int i = 0; i < o.wordCount; i++) {
            String word = words.get(RANDOM.nextInt(words.size()));
            if (o.capitalizeWords) {
                word = Character.toUpperCase(word.charAt(0)) + word.substring(1);
            }
            pieces.add(word);
        }
        pieces.addAll(custom);
        Collections.shuffle(pieces, RANDOM);

        String result = String.join(separator, pieces);
        double bits = o.wordCount * log2(words.size());

        if (o.appendTwoDigitNumber) {
            result += separator + String.format(Locale.ROOT, "%02d", RANDOM.nextInt(100));
            bits += log2(100);
        }
        // Palavras personalizadas são determinísticas: não acrescentam entropia.
        return new Result(result, bits);
    }

    /**
     * Prepara as palavras personalizadas: descarta vazias, divide quando pedido e, no modo
     * aleatório, recusa palavras com caracteres da lista de exclusão (em vez de alterá-las em silêncio).
     * Os caracteres ambíguos só valem para os sorteados: as palavras são escolha da pessoa.
     * No modo frase, as opções de exclusão não aparecem na tela e por isso não se aplicam.
     */
    private List<String> prepareTokens(Options o) throws GenerationException {
        List<String> result = new ArrayList<>();
        if (o.customTokens == null) return result;
        for (String token : o.customTokens) {
            if (token == null || token.isEmpty()) continue;
            if (!o.passphrase) {
                for (char c : token.toCharArray()) {
                    if (isExcluded(c, o)) {
                        throw new GenerationException("A palavra personalizada \"" + token
                            + "\" contém um caractere da lista de exclusão.");
                    }
                }
            }
            if (o.splitCustomTokens) result.addAll(splitToken(token));
            else result.add(token);
        }
        return result;
    }

    private static List<String> splitToken(String token) {
        List<String> pieces = new ArrayList<>();
        if (token.length() < 3) {
            pieces.add(token);
            return pieces;
        }
        int count = Math.min(token.length(), 2 + RANDOM.nextInt(2));
        TreeSet<Integer> cuts = new TreeSet<>();
        while (cuts.size() < count - 1) cuts.add(1 + RANDOM.nextInt(token.length() - 1));
        int previous = 0;
        for (int cut : cuts) {
            pieces.add(token.substring(previous, cut));
            previous = cut;
        }
        pieces.add(token.substring(previous));
        return pieces;
    }

    private static boolean isExcluded(char c, Options o) {
        return o.excludedCharacters != null && o.excludedCharacters.indexOf(c) >= 0;
    }

    private static boolean isAllowed(char c, Options o) {
        return !isExcluded(c, o) && !(o.removeAmbiguous && AMBIGUOUS.indexOf(c) >= 0);
    }

    private String clean(String source, Options o) {
        StringBuilder result = new StringBuilder();
        for (char c : source.toCharArray()) {
            if (isAllowed(c, o)) result.append(c);
        }
        return result.toString();
    }

    private String randomChar(String pool) {
        return String.valueOf(pool.charAt(RANDOM.nextInt(pool.length())));
    }

    private void validateLength(int length) throws GenerationException {
        if (length < MIN_LENGTH) throw new GenerationException("A senha precisa ter pelo menos " + MIN_LENGTH + " caracteres.");
        if (length > MAX_LENGTH) throw new GenerationException("O limite de comprimento é " + MAX_LENGTH + " caracteres.");
    }

    private static double log2(double value) {
        return Math.log(value) / Math.log(2.0);
    }
}
