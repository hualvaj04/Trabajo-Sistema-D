import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class Reto {
    private final int objetivo;
    private final List<Integer> numeros;

    public Reto(int objetivo, List<Integer> numeros) {
        this.objetivo = objetivo;
        this.numeros = new ArrayList<>(numeros);
    }

    public int getObjetivo() {
        return this.objetivo;
    }

    public List<Integer> getNumeros() {
        return new ArrayList<>(this.numeros);
    }

    public static Reto generarAleatorio() {
        Random aleatorio = new Random();
        int[] grandes = {25, 50, 75, 100};
        List<Integer> listaNumeros = new ArrayList<>();

        // 2 números grandes y 4 pequeños (del 1 al 10)
        listaNumeros.add(grandes[aleatorio.nextInt(grandes.length)]);
        listaNumeros.add(grandes[aleatorio.nextInt(grandes.length)]);
        for (int i = 0; i < 4; i++) {
            listaNumeros.add(aleatorio.nextInt(10) + 1);
        }

        int objetivo = 101 + aleatorio.nextInt(899); // Entre 101 y 999
        return new Reto(objetivo, listaNumeros);
    }

    @Override
    public String toString() {
        return "Objetivo: [" + objetivo + "] | Números disponibles: " + numeros;
    }
}