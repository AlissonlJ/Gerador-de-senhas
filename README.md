# Gerador de senhas

Aplicativo de desktop, feito em Java (Swing), para gerar senhas e frases de senha **localmente**, sem enviar nada a servidores.

## Por que criei

Percebi que precisava de uma senha diferente para cada site e queria parar de concentrar todas as minhas senhas na conta Google.

## História do projeto

- **V1 (HTML):** a primeira versão foi um programinha em HTML, a linguagem que mais domino. Serviu para validar a ideia de forma rápida.
- **Versão para Linux (este repositório):** depois que o app ficou pronto e configurado, fiz a versão para Linux, em Java (Swing), com a lógica de geração separada da interface.

<img width="1366" height="736" alt="gerador" src="https://github.com/user-attachments/assets/7f36dc52-c02d-41fe-a931-51f7124f131b" />

## Funcionalidades

- **Senha aleatória** de 8 a 64 caracteres, com letras maiúsculas e minúsculas, números e símbolos.
  - Opção de definir a quantidade exata de cada tipo.
  - Remoção de caracteres ambíguos (`1 l I 0 O o`) e lista própria de caracteres a excluir.
- **Frase de senha** com 6 a 10 palavras da lista [EFF Large Wordlist](https://www.eff.org/dice) (7.776 palavras), com separador e número final opcionais.
- **Palavras personalizadas** (opcional): podem ser divididas e misturadas na senha.
- **Estimativa de força** em bits de entropia, com uma barra de quatro níveis.
- **Copiar** com tentativa de limpar a área de transferência após 30 segundos e ao fechar o programa.
- **Histórico da sessão** opcional, desligado por padrão e guardado só na memória.

## Como funciona (e o que a estimativa significa)

- Os sorteios usam `java.security.SecureRandom`.
- A estimativa de entropia considera apenas a parte sorteada. Palavras personalizadas não somam entropia, porque são conhecidas por quem as escolheu.
- As faixas de força (`< 40` fraca, `40–60` média, `60–80` forte, `≥ 80` muito forte) são uma convenção do app: **não** são certificação nem previsão de tempo de quebra. A segurança real também depende do site e de como ele guarda as senhas.
- Com a configuração padrão, a frase de senha tem cerca de 84 bits (6 palavras + 2 dígitos).

## Requisitos

- JDK instalado (testado com JDK 21).
- Linux, macOS ou Windows. Desenvolvido e usado no Linux (Mint).

## Como compilar e executar

```bash
mkdir -p out
javac -d out src/*.java
cp src/eff_large_wordlist.txt out/
java -cp out Main
```

O arquivo `eff_large_wordlist.txt` precisa ficar junto das classes compiladas (ou dentro do `.jar`). Sem ele, apenas o modo **Frase de senha** deixa de funcionar e o programa mostra uma mensagem; o modo aleatório continua normal.

Para gerar um `.jar` executável:

```bash
jar cfe gerador-de-senhas.jar Main -C out .
java -jar gerador-de-senhas.jar
```

## Estrutura

```
.
├── src/
│   ├── Main.java                 # interface Swing
│   ├── PasswordGenerator.java    # geração e estimativa de entropia
│   ├── PasswordStrength.java     # classificação visual da entropia
│   └── eff_large_wordlist.txt    # lista EFF Large
├── README.md
├── LICENSE
└── .gitignore
```

A lógica de geração não depende da interface gráfica.

## Limitações conhecidas

- **Área de transferência:** a limpeza automática é uma _tentativa_. Gerenciadores de área de transferência e outros apps podem guardar cópias, e qualquer app pode ler o conteúdo enquanto ele estiver lá.
- **Memória:** strings em Java são imutáveis e não podem ser apagadas à força; as senhas ficam na memória até o coletor de lixo agir.
- **A senha fica visível na tela** enquanto está sendo exibida.
- O app **não guarda senhas**. Para usar uma senha diferente em cada site, você precisa guardá-las em algum lugar seguro, como um gerenciador de senhas (por exemplo, o KeePassXC, que funciona localmente).
- A lista de palavras da frase de senha está em inglês.

## Licenças e créditos

- O código deste projeto está sob a licença indicada no arquivo [LICENSE](LICENSE).
- A lista `eff_large_wordlist.txt` é a _EFF Long Wordlist_, da Electronic Frontier Foundation, e não faz parte da licença do código acima. Ela é distribuída sob licença Creative Commons com atribuição (CC BY 3.0 US); confira os termos atuais em <https://www.eff.org/dice>.
