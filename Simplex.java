import java.util.*;

public class Simplex {

    // -------------------------------------------------------
    // Constantes
    // -------------------------------------------------------
    static final double INFINITO   = Double.MAX_VALUE / 2;
    static final double TOLERANCIA = 1e-9; // margem para comparações com double

    // -------------------------------------------------------
    // Enum com os possíveis resultados do algoritmo
    // -------------------------------------------------------
    enum StatusSimplex {
        OTIMO,      // solução ótima encontrada
        ILIMITADO,  // a função objetivo cresce sem limite
        INVIAVEL    // não existe nenhuma solução viável
    }

    // -------------------------------------------------------
    // Classe que guarda o resultado final
    // -------------------------------------------------------
    static class ResultadoSimplex {
        StatusSimplex status;
        double        valorOtimo;
        double[]      solucao; // valor de cada variável x1, x2, ...

        ResultadoSimplex(StatusSimplex status) {
            this.status = status;
        }
    }

    static class FormaFolga {

        // índices das variáveis NÃO-BÁSICAS (ficam do lado direito das equações)
        TreeSet<Integer> naoBasicas;

        // índices das variáveis BÁSICAS (são isoladas no lado esquerdo)
        TreeSet<Integer> basicas;

        // coefRestricoes[i][j] = coeficiente de x[j] na equação de x[i]
        // (atenção: o sinal já está incorporado; a equação é x[i] = termosIndep[i] - soma(...))
        Map<Integer, Map<Integer, Double>> coefRestricoes;

        // termosIndep[i] = valor do lado direito da equação de x[i]
        Map<Integer, Double> termosIndep;

        // coefObjetivo[j] = coeficiente de x[j] na função objetivo
        Map<Integer, Double> coefObjetivo;

        // valorAtualObjetivo = parte constante da função objetivo (cresce a cada pivô)
        double valorAtualObjetivo;

        FormaFolga() {
            naoBasicas       = new TreeSet<>();
            basicas          = new TreeSet<>();
            coefRestricoes   = new HashMap<>();
            termosIndep      = new HashMap<>();
            coefObjetivo     = new HashMap<>();
            valorAtualObjetivo = 0.0;
        }

        // Retorna coefRestricoes[linhaBasica][colunaFolga], ou 0 se não existir
        double getCoef(int linhaBasica, int colunaFolga) {
            Map<Integer, Double> linha = coefRestricoes.get(linhaBasica);
            if (linha == null) return 0.0;
            return linha.getOrDefault(colunaFolga, 0.0);
        }

        // Define coefRestricoes[linhaBasica][colunaFolga] = valor
        void setCoef(int linhaBasica, int colunaFolga, double valor) {
            coefRestricoes
                .computeIfAbsent(linhaBasica, k -> new HashMap<>())
                .put(colunaFolga, valor);
        }
    }

    // -------------------------------------------------------
    // Imprime a forma de folga atual (útil para acompanhar
    // o passo a passo durante a execução)
    // -------------------------------------------------------
    static void imprimirFormaFolga(FormaFolga forma, int numeroPasso) {
        System.out.printf("%n=== Passo %d ===%n", numeroPasso);

        // Função objetivo
        System.out.printf("z = %.4f", forma.valorAtualObjetivo);
        for (int j : forma.naoBasicas) {
            double coef = forma.coefObjetivo.getOrDefault(j, 0.0);
            if (Math.abs(coef) > TOLERANCIA) {
                System.out.printf(" %s %.4f*x%d",
                    coef >= 0 ? "+" : "-", Math.abs(coef), j);
            }
        }
        System.out.println();

        // Restrições (equações das variáveis básicas)
        for (int i : forma.basicas) {
            System.out.printf("x%d = %.4f", i, forma.termosIndep.getOrDefault(i, 0.0));
            for (int j : forma.naoBasicas) {
                double coef = forma.getCoef(i, j);
                if (Math.abs(coef) > TOLERANCIA) {
                    // o sinal aparece invertido na impressão porque a equação é:
                    // x[i] = termosIndep[i] - coef*x[j]
                    System.out.printf(" %s %.4f*x%d",
                        coef <= 0 ? "+" : "-", Math.abs(coef), j);
                }
            }
            System.out.println();
        }

        // Solução básica atual (não-básicas = 0, básicas = termosIndep)
        System.out.print("Solução atual: ");
        int totalVariaveis = forma.naoBasicas.size() + forma.basicas.size();
        for (int k = 1; k <= totalVariaveis; k++) {
            if (forma.naoBasicas.contains(k))
                System.out.printf("x%d=0  ", k);
            else if (forma.basicas.contains(k))
                System.out.printf("x%d=%.4f  ", k, forma.termosIndep.getOrDefault(k, 0.0));
        }
        System.out.printf("%nz = %.4f%n", forma.valorAtualObjetivo);
    }

    static FormaFolga executarPivo(FormaFolga formaAtual,
                                   int variavelSainte,
                                   int variavelEntrante) {

        FormaFolga novaForma = new FormaFolga();

        // ---- Passo 1 ----
        // Isolar variavelEntrante na equação de variavelSainte:
        //   x[sainte] = termosIndep[sainte] - coef[sainte][entrante]*x[entrante] - ...
        //   =>  x[entrante] = termosIndep[sainte]/coef[sainte][entrante]
        //                   - soma( coef[sainte][j]/coef[sainte][entrante] * x[j] )  j != entrante
        //                   - (1/coef[sainte][entrante]) * x[sainte]

        double coefPivoEntrante = formaAtual.getCoef(variavelSainte, variavelEntrante);

        // novo lado direito da equação de x[entrante]
        double novoTermoIndepEntrante = formaAtual.termosIndep.getOrDefault(variavelSainte, 0.0)
                                        / coefPivoEntrante;
        novaForma.termosIndep.put(variavelEntrante, novoTermoIndepEntrante);

        // novos coeficientes das outras não-básicas na equação de x[entrante]
        for (int outraNaoBasica : formaAtual.naoBasicas) {
            if (outraNaoBasica == variavelEntrante) continue;
            double coefOriginal = formaAtual.getCoef(variavelSainte, outraNaoBasica);
            novaForma.setCoef(variavelEntrante, outraNaoBasica,
                              coefOriginal / coefPivoEntrante);
        }

        // coeficiente de x[sainte] na nova equação de x[entrante]
        novaForma.setCoef(variavelEntrante, variavelSainte,
                          1.0 / coefPivoEntrante);

        // ---- Passo 2 ----
        // Atualizar as equações de todas as outras variáveis básicas
        for (int outraBasica : formaAtual.basicas) {
            if (outraBasica == variavelSainte) continue;

            double coefOubraBasicaComEntrante = formaAtual.getCoef(outraBasica, variavelEntrante);

            // novo lado direito
            double novoTermoIndep = formaAtual.termosIndep.getOrDefault(outraBasica, 0.0)
                                    - coefOubraBasicaComEntrante * novoTermoIndepEntrante;
            novaForma.termosIndep.put(outraBasica, novoTermoIndep);

            // novos coeficientes das outras não-básicas
            for (int outraNaoBasica : formaAtual.naoBasicas) {
                if (outraNaoBasica == variavelEntrante) continue;
                double coefAtual      = formaAtual.getCoef(outraBasica, outraNaoBasica);
                double coefNovoLinha  = novaForma.getCoef(variavelEntrante, outraNaoBasica);
                novaForma.setCoef(outraBasica, outraNaoBasica,
                                  coefAtual - coefOubraBasicaComEntrante * coefNovoLinha);
            }

            // coeficiente de x[sainte] na equação de outraBasica
            double coefSainteNaLinhaEntrante = novaForma.getCoef(variavelEntrante, variavelSainte);
            novaForma.setCoef(outraBasica, variavelSainte,
                              -coefOubraBasicaComEntrante * coefSainteNaLinhaEntrante);
        }

        // ---- Passo 3 ----
        // Atualizar a função objetivo substituindo x[entrante] pela nova expressão
        double coefEntranteNaObjetivo = formaAtual.coefObjetivo.getOrDefault(variavelEntrante, 0.0);

        novaForma.valorAtualObjetivo = formaAtual.valorAtualObjetivo
                                       + coefEntranteNaObjetivo * novoTermoIndepEntrante;

        for (int outraNaoBasica : formaAtual.naoBasicas) {
            if (outraNaoBasica == variavelEntrante) continue;
            double coefAtualObjetivo  = formaAtual.coefObjetivo.getOrDefault(outraNaoBasica, 0.0);
            double coefNovoNaLinha    = novaForma.getCoef(variavelEntrante, outraNaoBasica);
            novaForma.coefObjetivo.put(outraNaoBasica,
                coefAtualObjetivo - coefEntranteNaObjetivo * coefNovoNaLinha);
        }

        // coeficiente de x[sainte] na função objetivo atualizada
        double coefSainteNaLinhaEntrante = novaForma.getCoef(variavelEntrante, variavelSainte);
        novaForma.coefObjetivo.put(variavelSainte,
            -coefEntranteNaObjetivo * coefSainteNaLinhaEntrante);

        // ---- Passo 4 ----
        // Atualizar os conjuntos: trocar sainte <-> entrante
        novaForma.naoBasicas.addAll(formaAtual.naoBasicas);
        novaForma.basicas.addAll(formaAtual.basicas);

        novaForma.naoBasicas.remove(variavelEntrante); // entrante sai de naoBasicas
        novaForma.naoBasicas.add(variavelSainte);      // sainte entra em naoBasicas

        novaForma.basicas.remove(variavelSainte);      // sainte sai de basicas
        novaForma.basicas.add(variavelEntrante);       // entrante entra em basicas

        return novaForma;
    }

    static FormaFolga inicializarSimplex(int numVariaveis,
                                         int numRestricoes,
                                         double[][] matrizRestricoes,
                                         double[]   ladoDireito,
                                         double[]   coeficientesObjetivo) {

        // Montar forma de folga básica:
        //   variáveis originais: x1..xN   (índices 1..numVariaveis)
        //   variáveis de folga:  xN+1..xN+M (índices numVariaveis+1..numVariaveis+numRestricoes)
        FormaFolga formaInicial = new FormaFolga();

        for (int j = 1; j <= numVariaveis; j++)
            formaInicial.naoBasicas.add(j);

        for (int i = 1; i <= numRestricoes; i++) {
            int indiceVariavelFolga = numVariaveis + i;
            formaInicial.basicas.add(indiceVariavelFolga);
            formaInicial.termosIndep.put(indiceVariavelFolga, ladoDireito[i - 1]);
            for (int j = 1; j <= numVariaveis; j++) {
                formaInicial.setCoef(indiceVariavelFolga, j, matrizRestricoes[i - 1][j - 1]);
            }
        }

        for (int j = 1; j <= numVariaveis; j++)
            formaInicial.coefObjetivo.put(j, coeficientesObjetivo[j - 1]);

        formaInicial.valorAtualObjetivo = 0.0;

        // Checar se a solução trivial (todas variáveis = 0) já é viável
        // Isso ocorre quando todos ladoDireito[i] >= 0
        int indicePiorRestricao    = -1;
        double menorLadoDireito    = 0.0;

        for (int i = 1; i <= numRestricoes; i++) {
            double valorAtual = formaInicial.termosIndep.getOrDefault(numVariaveis + i, 0.0);
            if (valorAtual < menorLadoDireito) {
                menorLadoDireito     = valorAtual;
                indicePiorRestricao  = i;
            }
        }

        if (indicePiorRestricao == -1) {
            // Solução trivial é viável, retornar a forma de folga diretamente
            return formaInicial;
        }

        FormaFolga formaAuxiliar = new FormaFolga();

        formaAuxiliar.naoBasicas.addAll(formaInicial.naoBasicas);
        formaAuxiliar.naoBasicas.add(0); // x0 = variável artificial

        formaAuxiliar.basicas.addAll(formaInicial.basicas);
        formaAuxiliar.valorAtualObjetivo = 0.0;

        for (int i = 1; i <= numRestricoes; i++) {
            int indiceVariavelFolga = numVariaveis + i;
            formaAuxiliar.termosIndep.put(indiceVariavelFolga,
                formaInicial.termosIndep.get(indiceVariavelFolga));
            for (int j : formaInicial.naoBasicas)
                formaAuxiliar.setCoef(indiceVariavelFolga, j,
                    formaInicial.getCoef(indiceVariavelFolga, j));
            formaAuxiliar.setCoef(indiceVariavelFolga, 0, -1.0); // coeficiente de x0
        }

        // objetivo do auxiliar: maximizar -x0
        formaAuxiliar.coefObjetivo.put(0, -1.0);

        // Tornar a solução viável para L_aux pivotando:
        // x0 entra e a variável de folga com menor ladoDireito sai
        int variavelFolgaDoPiorCaso = numVariaveis + indicePiorRestricao;
        formaAuxiliar = executarPivo(formaAuxiliar, variavelFolgaDoPiorCaso, 0);

        // Resolver L_aux com o loop principal do Simplex
        formaAuxiliar = loopPrincipal(formaAuxiliar, false);

        // Verificar se x0 = 0 na solução ótima de L_aux
        double valorX0 = 0.0;
        if (formaAuxiliar.basicas.contains(0))
            valorX0 = formaAuxiliar.termosIndep.getOrDefault(0, 0.0);

        if (valorX0 > TOLERANCIA)
            return null; // problema original é INVIÁVEL

        // Se x0 ainda está na base com valor 0, remover por um pivô degenerado
        if (formaAuxiliar.basicas.contains(0)) {
            int variavelParaSubstituirX0 = -1;
            for (int j : formaAuxiliar.naoBasicas) {
                if (j != 0 && Math.abs(formaAuxiliar.getCoef(0, j)) > TOLERANCIA) {
                    variavelParaSubstituirX0 = j;
                    break;
                }
            }
            if (variavelParaSubstituirX0 != -1)
                formaAuxiliar = executarPivo(formaAuxiliar, 0, variavelParaSubstituirX0);
            else {
                // Remover x0 manualmente (linha degenerada)
                formaAuxiliar.basicas.remove(0);
                formaAuxiliar.termosIndep.remove(0);
                formaAuxiliar.coefRestricoes.remove(0);
            }
        }

        // Remover x0 de todas as estruturas
        formaAuxiliar.naoBasicas.remove(0);
        for (int i : formaAuxiliar.basicas)
            formaAuxiliar.coefRestricoes.getOrDefault(i, new HashMap<>()).remove(0);
        formaAuxiliar.coefObjetivo.remove(0);

        // Restaurar a função objetivo original na forma de folga atual.
        // Precisamos substituir as variáveis básicas pela expressão delas.
        for (int j : formaAuxiliar.naoBasicas)
            formaAuxiliar.coefObjetivo.put(j, 0.0);
        formaAuxiliar.valorAtualObjetivo = 0.0;

        for (int j = 1; j <= numVariaveis; j++) {
            double coefOriginal = coeficientesObjetivo[j - 1];
            if (Math.abs(coefOriginal) < TOLERANCIA) continue;

            if (formaAuxiliar.naoBasicas.contains(j)) {
                // x[j] ainda não-básica: adicionar diretamente
                formaAuxiliar.coefObjetivo.merge(j, coefOriginal, Double::sum);
            } else {
                // x[j] é básica: substituir pela expressão dela
                formaAuxiliar.valorAtualObjetivo +=
                    coefOriginal * formaAuxiliar.termosIndep.getOrDefault(j, 0.0);

                for (int jj : formaAuxiliar.naoBasicas) {
                    double coefNaEquacao = formaAuxiliar.getCoef(j, jj);
                    double coefAtual     = formaAuxiliar.coefObjetivo.getOrDefault(jj, 0.0);
                    formaAuxiliar.coefObjetivo.put(jj, coefAtual - coefOriginal * coefNaEquacao);
                }
            }
        }

        return formaAuxiliar;
    }


    static FormaFolga loopPrincipal(FormaFolga forma, boolean mostrarPassos) {
        int numeroPasso = 1;

        while (true) {
            // ---- Escolher a variável ENTRANTE ----
            // Regra de Bland: pegar o MENOR índice com coeficiente positivo
            // na função objetivo. Isso garante terminação (evita ciclagem).
            int variavelEntrante = -1;
            for (int j : forma.naoBasicas) {
                double coef = forma.coefObjetivo.getOrDefault(j, 0.0);
                if (coef > TOLERANCIA) {
                    if (variavelEntrante == -1 || j < variavelEntrante)
                        variavelEntrante = j;
                }
            }

            // Se nenhum coeficiente é positivo, a solução atual já é ótima
            if (variavelEntrante == -1) break;

            int    variavelSainte = -1;
            double razaoMinima    = INFINITO;

            for (int i : forma.basicas) {
                double coefBasicaComEntrante = forma.getCoef(i, variavelEntrante);
                if (coefBasicaComEntrante > TOLERANCIA) {
                    double razao = forma.termosIndep.getOrDefault(i, 0.0)
                                   / coefBasicaComEntrante;
                    // Regra de Bland para desempate: menor índice
                    if (razao < razaoMinima - TOLERANCIA
                            || (Math.abs(razao - razaoMinima) < TOLERANCIA
                                && i < variavelSainte)) {
                        razaoMinima    = razao;
                        variavelSainte = i;
                    }
                }
            }

            // Se nenhuma variável básica limita o crescimento: ILIMITADO
            // (sinalizado pelo chamador via resultado null de variavelSainte)
            if (variavelSainte == -1) break;

            if (mostrarPassos) {
                System.out.printf("%nEntrante: x%d  |  Sainte: x%d  |  Razão mínima = %.4f%n",
                    variavelEntrante, variavelSainte, razaoMinima);
            }

            // ---- Executar o pivô ----
            forma = executarPivo(forma, variavelSainte, variavelEntrante);

            if (mostrarPassos)
                imprimirFormaFolga(forma, numeroPasso++);
        }

        return forma;
    }

    static ResultadoSimplex resolverSimplex(int      numVariaveis,
                                            int      numRestricoes,
                                            double[][] matrizRestricoes,
                                            double[]   ladoDireito,
                                            double[]   coeficientesObjetivo,
                                            boolean    mostrarPassos) {

        // ---- Passo 1: Inicializar (verificar viabilidade) ----
        FormaFolga formaAtual = inicializarSimplex(
            numVariaveis, numRestricoes,
            matrizRestricoes, ladoDireito, coeficientesObjetivo
        );

        if (formaAtual == null) {
            ResultadoSimplex resultado = new ResultadoSimplex(StatusSimplex.INVIAVEL);
            return resultado;
        }

        if (mostrarPassos) {
            System.out.println("\n--- Forma de folga inicial ---");
            imprimirFormaFolga(formaAtual, 0);
        }

        // ---- Passo 2: Loop principal ----
        // Antes do loop, verificar se alguma variável entrante existe.
        // (reutilizamos loopPrincipal para não duplicar código)
        boolean existeVariavelEntrante = false;
        for (int j : formaAtual.naoBasicas) {
            if (formaAtual.coefObjetivo.getOrDefault(j, 0.0) > TOLERANCIA) {
                existeVariavelEntrante = true;
                break;
            }
        }

        // Verificar se é ilimitado antes de entrar no loop
        // (caso a variável entrante não tenha nenhuma limitante)
        if (existeVariavelEntrante) {
            int primeiraEntrante = -1;
            for (int j : formaAtual.naoBasicas) {
                if (formaAtual.coefObjetivo.getOrDefault(j, 0.0) > TOLERANCIA) {
                    primeiraEntrante = j;
                    break;
                }
            }
            boolean temLimitante = false;
            for (int i : formaAtual.basicas) {
                if (formaAtual.getCoef(i, primeiraEntrante) > TOLERANCIA) {
                    temLimitante = true;
                    break;
                }
            }
            if (!temLimitante)
                return new ResultadoSimplex(StatusSimplex.ILIMITADO);
        }

        formaAtual = loopPrincipal(formaAtual, mostrarPassos);

        // Verificar ilimitado após loop (variavelSainte não encontrada no último passo)
        // O loop já encerrou; se a sainte nunca foi encontrada para a entrante,
        // a forma final não avançou para o ótimo — detectamos via coeficiente positivo restante
        for (int j : formaAtual.naoBasicas) {
            if (formaAtual.coefObjetivo.getOrDefault(j, 0.0) > TOLERANCIA) {
                // Ainda há coeficiente positivo mas nenhuma sainte → ilimitado
                boolean temLimitante = false;
                for (int i : formaAtual.basicas) {
                    if (formaAtual.getCoef(i, j) > TOLERANCIA) {
                        temLimitante = true;
                        break;
                    }
                }
                if (!temLimitante)
                    return new ResultadoSimplex(StatusSimplex.ILIMITADO);
            }
        }

        // ---- Passo 3: Extrair a solução ótima ----
        ResultadoSimplex resultado = new ResultadoSimplex(StatusSimplex.OTIMO);
        resultado.valorOtimo = formaAtual.valorAtualObjetivo;
        resultado.solucao    = new double[numVariaveis];

        for (int j = 1; j <= numVariaveis; j++) {
            if (formaAtual.basicas.contains(j))
                resultado.solucao[j - 1] = formaAtual.termosIndep.getOrDefault(j, 0.0);
            else
                resultado.solucao[j - 1] = 0.0;
        }

        return resultado;
    }

    // -------------------------------------------------------
    // Imprime o resultado final de forma organizada
    // -------------------------------------------------------
    static void imprimirResultado(ResultadoSimplex resultado, int numVariaveis) {
        System.out.println("\n========================================");
        System.out.println("              RESULTADO FINAL           ");
        System.out.println("========================================");

        switch (resultado.status) {
            case OTIMO:
                System.out.println("Status: ÓTIMO ENCONTRADO");
                System.out.printf("Valor ótimo da função objetivo: z* = %.6f%n",
                    resultado.valorOtimo);
                System.out.println("Valores das variáveis:");
                for (int j = 1; j <= numVariaveis; j++)
                    System.out.printf("  x%d = %.6f%n", j, resultado.solucao[j - 1]);
                break;

            case ILIMITADO:
                System.out.println("Status: ILIMITADO");
                System.out.println("A função objetivo cresce sem limite (sem solução ótima finita).");
                break;

            case INVIAVEL:
                System.out.println("Status: INVIÁVEL");
                System.out.println("Não existe nenhuma solução que satisfaça todas as restrições.");
                break;
        }
        System.out.println("========================================");
    }

    // ===========================================================
    // EXEMPLOS
    // ===========================================================

    // Exemplo 1 — CLRS09 p. 864
    // Maximizar  3*x1 + x2 + 2*x3
    // Sujeito a:
    //   x1  +  x2 + 3*x3 <= 30
    //   2*x1 + 2*x2 + 5*x3 <= 24
    //   4*x1 +  x2 + 2*x3 <= 36
    //   x1, x2, x3 >= 0
    //
    // Solução esperada: z* = 28,  x1=8, x2=4, x3=0
    static void exemploDoLivroClrs() {
        System.out.println("\n#############################################");
        System.out.println("EXEMPLO 1 — Do livro CLRS09, página 864");
        System.out.println("Maximizar  3*x1 + x2 + 2*x3");
        System.out.println("s.a.:  x1 +  x2 + 3*x3 <= 30");
        System.out.println("      2*x1 + 2*x2 + 5*x3 <= 24");
        System.out.println("      4*x1 +  x2 + 2*x3 <= 36");
        System.out.println("      x1, x2, x3 >= 0");
        System.out.println("#############################################");

        int numVariaveis  = 3;
        int numRestricoes = 3;

        double[][] matrizRestricoes = {
            {1, 1, 3},
            {2, 2, 5},
            {4, 1, 2}
        };
        double[] ladoDireito          = {30, 24, 36};
        double[] coeficientesObjetivo = {3, 1, 2};

        ResultadoSimplex resultado = resolverSimplex(
            numVariaveis, numRestricoes,
            matrizRestricoes, ladoDireito, coeficientesObjetivo,
            true // mostrar passo a passo
        );

        imprimirResultado(resultado, numVariaveis);
    }

    // Exemplo 2 — Problema simples com 2 variáveis (fácil de visualizar geometricamente)
    // Maximizar  x1 + x2
    // Sujeito a:
    //   x1 <= 4
    //   x2 <= 3
    //   x1 + x2 <= 6
    //   x1, x2 >= 0
    //
    // Solução esperada: z* = 6  (ex: x1=3, x2=3)
    static void exemploSimples2D() {
        System.out.println("\n#############################################");
        System.out.println("EXEMPLO 2 — Problema 2D (fácil de visualizar)");
        System.out.println("Maximizar  x1 + x2");
        System.out.println("s.a.:  x1 <= 4");
        System.out.println("       x2 <= 3");
        System.out.println("       x1 + x2 <= 6");
        System.out.println("       x1, x2 >= 0");
        System.out.println("#############################################");

        int numVariaveis  = 2;
        int numRestricoes = 3;

        double[][] matrizRestricoes = {
            {1, 0},
            {0, 1},
            {1, 1}
        };
        double[] ladoDireito          = {4, 3, 6};
        double[] coeficientesObjetivo = {1, 1};

        ResultadoSimplex resultado = resolverSimplex(
            numVariaveis, numRestricoes,
            matrizRestricoes, ladoDireito, coeficientesObjetivo,
            true
        );

        imprimirResultado(resultado, numVariaveis);
    }

    // Exemplo 3 — Problema Inviável
    // Maximizar  x1 + x2
    // Sujeito a:
    //   -x1 - x2 <= -10   (equivale a x1 + x2 >= 10)
    //    x1       <=  4
    //         x2  <=  4
    //   x1, x2 >= 0
    //
    // Inviável: x1<=4 e x2<=4 implica x1+x2<=8 < 10
    static void exemploInviavel() {
        System.out.println("\n#############################################");
        System.out.println("EXEMPLO 3 — Problema Inviável");
        System.out.println("Maximizar  x1 + x2");
        System.out.println("s.a.:  -x1 - x2 <= -10  (ou seja, x1+x2 >= 10)");
        System.out.println("        x1 <= 4");
        System.out.println("        x2 <= 4");
        System.out.println("        x1, x2 >= 0");
        System.out.println("Inviável: x1<=4 e x2<=4 => x1+x2<=8, impossível >= 10");
        System.out.println("#############################################");

        int numVariaveis  = 2;
        int numRestricoes = 3;

        double[][] matrizRestricoes = {
            {-1, -1},
            { 1,  0},
            { 0,  1}
        };
        double[] ladoDireito          = {-10, 4, 4};
        double[] coeficientesObjetivo = {1, 1};

        ResultadoSimplex resultado = resolverSimplex(
            numVariaveis, numRestricoes,
            matrizRestricoes, ladoDireito, coeficientesObjetivo,
            false
        );

        imprimirResultado(resultado, numVariaveis);
    }

    // Exemplo 4 — Problema Ilimitado
    // Maximizar  x1 + x2
    // Sujeito a:
    //   x1 - x2 <= 1
    //   x1, x2 >= 0
    //
    // x2 pode crescer indefinidamente (nenhuma restrição limita x2 superiormente)
    static void exemploIlimitado() {
        System.out.println("\n#############################################");
        System.out.println("EXEMPLO 4 — Problema Ilimitado");
        System.out.println("Maximizar  x1 + x2");
        System.out.println("s.a.:  x1 - x2 <= 1");
        System.out.println("       x1, x2 >= 0");
        System.out.println("Ilimitado: x2 pode crescer sem restrição");
        System.out.println("#############################################");

        int numVariaveis  = 2;
        int numRestricoes = 1;

        double[][] matrizRestricoes = {
            {1, -1}
        };
        double[] ladoDireito          = {1};
        double[] coeficientesObjetivo = {1, 1};

        ResultadoSimplex resultado = resolverSimplex(
            numVariaveis, numRestricoes,
            matrizRestricoes, ladoDireito, coeficientesObjetivo,
            false
        );

        imprimirResultado(resultado, numVariaveis);
    }

    // ===========================================================
    // MAIN
    // ===========================================================
    public static void main(String[] args) {
        System.out.println("=============================================");
        System.out.println("   ALGORITMO SIMPLEX — CLRS09 Capítulo 29   ");
        System.out.println("=============================================");
        System.out.println("Forma padrão: max c^T * x, s.a. A*x <= b, x >= 0");
        System.out.println("Método: Forma de Folga + Regra de Bland");

        exemploDoLivroClrs();
        exemploSimples2D();
        exemploInviavel();
        exemploIlimitado();
    }
}
