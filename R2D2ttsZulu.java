import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Iterator;

// Une application en ligne de commande affiche ses résultats sur la console.
@SuppressWarnings("java:S106")
public class R2D2ttsZulu {
    private static final double FMIN = 150.0;
    private static final double FMAX = 3000.0;
    private static final String ALPHABET = "AÀBCÇDEÉÈFGHIJKLMNOPQRSTUVWXYZaàâbcçdeéèêëfgh'" +
            "iîïjklmnoôöpqrstuùvwxyz0123456789.;?";

    /**
     * Caractères réellement "prononçables" par R2D2 : lettres et chiffres.
     * On retire donc l'apostrophe et les signes de ponctuation, qui sont
     * traduits par des silences. Le premier caractère est 'A' (Fmin) et le
     * dernier est '9' (Fmax), comme demandé dans le sujet.
     */
    private static final String PRONONCABLES =
            "AÀBCÇDEÉÈFGHIJKLMNOPQRSTUVWXYZ"
                    + "aàâbcçdeéèêëfgh"
                    + "iîïjklmnoôöpqrstuùvwxyz"
                    + "0123456789";

    private static final double FREQUENCY_STEP = (FMAX - FMIN) / (PRONONCABLES.length() - 1);
    private static final String VOYELLES = "AÀEÉÈIOUYaàâeéèêëiîïoôöuùy";
    private static final String PONCTUATION = ",;:.?!";

    private static final int DUREE_VOYELLE_MS = 100;
    private static final int DUREE_CONSONNE_CHIFFRE_MS = 50;
    private static final int PAUSE_ENTRE_LETTRES_MS = 5;
    private static final int DUREE_ESPACE_MS = 50;
    private static final int DUREE_POINT_MS = 200;
    private static final int DUREE_PONCTUATION_MS = 150;
    private static final int DUREE_SILENCE_FINAL_MS = 200;

    /**
     * Amplitude des sinusoïdes. 0.5 laisse de la marge et évite l'écrêtage.
     */
    private static final double AMPLITUDE = 0.5;

    /**
     * Durée du fondu entrée/sortie appliqué à chaque son élémentaire.
     * C'est l'amélioration optionnelle proposée dans le sujet pour éviter
     * les "clics" dus à l'arrêt brutal des sinusoïdes.
     */
    private static final int DUREE_FONDU_MS = 2;

    private static final class Options {
        String fichierTexte;
        String texteDirect;
        String fichierWav;
        boolean jouer = true;
    }

    private static String valeurOption(Iterator<String> arguments, String option) {
        if (!arguments.hasNext()) {
            throw new IllegalArgumentException("Option " + option + " : valeur manquante.");
        }
        return arguments.next();
    }

    private static Options lireOptions(String[] args) {
        Options options = new Options();
        Iterator<String> arguments = Arrays.asList(args).iterator();
        while (arguments.hasNext()) {
            String arg = arguments.next();
            if ("-f".equals(arg) || "--fichier".equals(arg)) {
                options.fichierTexte = valeurOption(arguments, arg);
            } else if ("-t".equals(arg) || "--texte".equals(arg)) {
                options.texteDirect = valeurOption(arguments, arg);
            } else if ("-o".equals(arg) || "--output".equals(arg)) {
                options.fichierWav = valeurOption(arguments, arg);
            } else if ("--no-play".equals(arg)) {
                options.jouer = false;
            } else if ("-h".equals(arg) || "--help".equals(arg)) {
                return null;
            } else {
                throw new IllegalArgumentException("Option inconnue : " + arg);
            }
        }
        return options;
    }

    public static void main(String[] args) {
        Options options;
        try {
            options = lireOptions(args);
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            afficherUsage();
            return;
        }
        if (options == null) {
            afficherUsage();
            return;
        }
        String fichierTexte = options.fichierTexte;
        String texteDirect = options.texteDirect;
        String fichierWav = options.fichierWav;
        boolean jouer = options.jouer;

        String texte;
        try {
            texte = choisirTexte(texteDirect, fichierTexte);
        } catch (IOException e) {
            System.err.println("Erreur de lecture : " + e.getMessage());
            return;
        }

        // Le sujet demande un fichier .wav : on ajoute l'extension si elle manque.
        if (fichierWav != null && !fichierWav.toLowerCase().endsWith(".wav")) {
            fichierWav = fichierWav + ".wav";
        }

        if (texte == null || texte.trim().isEmpty()) {
            System.err.println("Aucun texte à lire.");
            afficherUsage();
            return;
        }

        double[] son = sonDuTexte(texte);
        System.out.println("Durée du texte : " + dureeDuTexteMs(texte) + " ms ("
                + son.length + " échantillons).");

        if (jouer) {
            try {
                StdAudio.play(son);
            } catch (ExceptionInInitializerError | RuntimeException e) {
                System.err.println("Impossible de jouer le son : " + messageErreur(e));
            }
        }

        if (fichierWav != null) {
            try {
                StdAudio.save(fichierWav, son);
                System.out.println("Son enregistré dans : " + fichierWav);
            } catch (ExceptionInInitializerError | RuntimeException e) {
                System.err.println("Impossible d'enregistrer le son : " + messageErreur(e));
            }
        }
    }

    private static String choisirTexte(String texteDirect, String fichierTexte) throws IOException {
        if (texteDirect != null) {
            return texteDirect;
        }
        if (fichierTexte != null) {
            return lireFichier(fichierTexte);
        }
        return lireEntreeStandard();
    }

    /**
     * Affiche l'aide en ligne de commande.
     */
    private static void afficherUsage() {
        System.out.println("Usage : java R2D2ttsZulu [options]");
        System.out.println("  -f, --fichier <fichier.txt>   lit le texte dans un fichier");
        System.out.println("  -t, --texte \"...\"             lit le texte directement en argument");
        System.out.println("  -o, --output <fichier.wav>    enregistre le son dans un fichier WAV");
        System.out.println("      --no-play                 ne joue pas le son (utile avec -o)");
        System.out.println("  -h, --help                    affiche cette aide");
        System.out.println();
        System.out.println("Sans option, le texte est lu sur l'entrée standard.");
    }

    /**
     * Extrait un message lisible d'une exception (y compris sa cause).
     *
     * @param e l'exception
     * @return le message à afficher
     */
    private static String messageErreur(Throwable e) {
        String message = e.getMessage();
        if (message == null && e.getCause() != null) {
            message = e.getCause().getMessage();
        }
        return message == null ? e.toString() : message;
    }

    /**
     * Lit tout le texte de l'entrée standard.
     *
     * @return le texte lu
     * @throws IOException en cas de problème de lecture
     */
    private static String lireEntreeStandard() throws IOException {
        StringBuilder texte = new StringBuilder();
        try (BufferedReader lecteur = new BufferedReader(
                new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            String ligne;
            while ((ligne = lecteur.readLine()) != null) {
                texte.append(ligne).append('\n');
            }
        }
        return texte.toString();
    }

    /**
     * Lit un fichier texte en UTF-8.
     *
     * @param nomFichier le nom du fichier
     * @return le contenu du fichier
     * @throws IOException en cas de problème de lecture
     */
    private static String lireFichier(String nomFichier) throws IOException {
        return new String(Files.readAllBytes(Paths.get(nomFichier)), StandardCharsets.UTF_8);
    }

    /**
     * Traduit la chaine fournie en entrée en
     * un tableau d'échantillons représentant le signal audio
     * @param texte le texte à lire
     * @return le tableau des échantillons du signal audio
     */
    private static double[] sonDuTexte(String texte) {
        double[] son = new double[nombreEchantillonsDuTexte(texte)];
        int position = 0;

        for (int i = 0; i < texte.length(); i++) {
            char symbole = texte.charAt(i);
            double[] sonSymbole = sonDuSymbole(symbole);

            System.arraycopy(sonSymbole, 0, son, position, sonSymbole.length);
            position += sonSymbole.length;

            // Petit silence entre deux lettres/chiffres prononçables.
            if (frequence(symbole) > 0.0) {
                position += nombreEchantillons(PAUSE_ENTRE_LETTRES_MS);
            }
        }

        // Les échantillons restants sont déjà à 0.0 : c'est le silence final.
        return son;
    }

    /**
     * Génère le signal audio associé à un symbole 'prononçable'
     * @param symbole
     * @return le tableau des échantillons du signal audio
     */
    private static double[] sonDuSymbole(char symbole) {
        // Pour la ponctuation ou un espace, frequence() renvoie 0.0 :
        // sinus(0.0, duree) produit donc un silence de la bonne durée.
        return sinus(frequence(symbole), dureeSymboleMs(symbole));
    }

    /**
     * Calcule la durée audio du symbole en paramètre
     * @param symbole
     * @return durée en ms
     */
    private static int dureeSymboleMs(char symbole) {
        if (frequence(symbole) > 0.0) {
            return VOYELLES.indexOf(symbole) >= 0
                    ? DUREE_VOYELLE_MS
                    : DUREE_CONSONNE_CHIFFRE_MS;
        }

        if (Character.isWhitespace(symbole)) {
            return DUREE_ESPACE_MS;
        }

        if (symbole == '.') {
            return DUREE_POINT_MS;
        }

        if (PONCTUATION.indexOf(symbole) >= 0) {
            return DUREE_PONCTUATION_MS;
        }

        // Apostrophe, tiret, parenthèses, etc.
        if (!Character.isLetterOrDigit(symbole)) {
            return DUREE_PONCTUATION_MS;
        }

        // Lettre non prévue par l'alphabet du sujet : on l'ignore.
        return 0;
    }

    /**
     * Calcule la durée audio du texte en paramètre
     * @param texte
     * @return durée en ms
     */
    private static int dureeDuTexteMs(String texte) {
        int nbEchantillons = nombreEchantillonsDuTexte(texte);
        return (int) Math.round(nbEchantillons * 1000.0 / StdAudio.SAMPLE_RATE);
    }

    /**
     * Calcule la fréquence de la sinusoïde associée au symbole
     * en paramètre.
     * @param symbole
     * @return fréquence associée au symbole, 0 si pas prononçable.
     */
    private static double frequence(char symbole) {
        // Le caractère doit faire partie de l'alphabet du sujet.
        if (ALPHABET.indexOf(symbole) < 0) {
            return 0.0;
        }

        int index = PRONONCABLES.indexOf(symbole);
        if (index < 0) {
            // Ponctuation, apostrophe : pas de son, seulement un silence.
            return 0.0;
        }

        // 'A' est à l'indice 0 -> Fmin ; '9' est au dernier indice -> Fmax.
        return FMIN + index * FREQUENCY_STEP;
    }

    /**
     * Génère un signal sinusoïdal pur
     * @param frequence
     * @param dureeMs
     * @return tableau des échantillons
     */
    private static double[] sinus(double frequence, int dureeMs) {
        int nbEchantillons = nombreEchantillons(dureeMs);
        double[] son = new double[nbEchantillons];

        int nbEchantillonsFondu = Math.min(nbEchantillons / 2,
                nombreEchantillons(DUREE_FONDU_MS));

        for (int i = 0; i < nbEchantillons; i++) {
            double t = i / (double) StdAudio.SAMPLE_RATE;
            double valeur = AMPLITUDE * Math.sin(2.0 * Math.PI * frequence * t);

            // Fondu entrée/sortie pour éviter les clics (amélioration optionnelle).
            if (i < nbEchantillonsFondu) {
                valeur *= (i + 1.0) / (nbEchantillonsFondu + 1.0);
            } else if (i >= nbEchantillons - nbEchantillonsFondu) {
                valeur *= (nbEchantillons - i) / (nbEchantillonsFondu + 1.0);
            }

            son[i] = valeur;
        }

        return son;
    }

    /**
     * Convertit une durée en millisecondes en nombre d'échantillons.
     *
     * @param dureeMs durée en ms
     * @return nombre d'échantillons correspondant
     */
    private static int nombreEchantillons(int dureeMs) {
        return (int) Math.round((long) dureeMs * StdAudio.SAMPLE_RATE / 1000.0);
    }

    /**
     * Calcule le nombre total d'échantillons du texte, silences compris.
     *
     * @param texte le texte à lire
     * @return le nombre d'échantillons du signal complet
     */
    private static int nombreEchantillonsDuTexte(String texte) {
        int total = 0;

        for (int i = 0; i < texte.length(); i++) {
            char symbole = texte.charAt(i);
            total += nombreEchantillons(dureeSymboleMs(symbole));

            if (frequence(symbole) > 0.0) {
                total += nombreEchantillons(PAUSE_ENTRE_LETTRES_MS);
            }
        }

        total += nombreEchantillons(DUREE_SILENCE_FINAL_MS);
        return total;
    }

}