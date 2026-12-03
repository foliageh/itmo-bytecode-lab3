# Руководство по сборке, запуску и возможностям анализатора

Консольное приложение для статического анализа байткода JVM внутри `.jar`-архивов с помощью стандартного **Class-File API (`java.lang.classfile`)** из JDK 25 (без запуска исследуемого приложения и без загрузки классов через Reflection).

## Требования

- **JDK 25** (например, Amazon Corretto 25)
- Gradle Wrapper (`./gradlew` / `gradlew.bat`), входящий в репозиторий

## Сборка и запуск тестов

```bash
# Компиляция и запуск всех тестов (JUnit 5)
./gradlew check

# На Windows (PowerShell / cmd):
.\gradlew.bat check
```

## Запуск программы

```bash
# Базовый запуск (позиционные аргументы: <input.jar> [output.json])
./gradlew run --args="src/main/resources/sample.jar reports/sample-report.json"

# Запуск с явными флагами
./gradlew run --args="-i src/main/resources/fescar.jar -o reports/fescar-report.json"

# Вывод в консоль метрик для всех классов (а не только топ-10 для крупных JAR)
./gradlew run --args="-i src/main/resources/fescar.jar -o reports/fescar-report.json --all-classes"

# Справка по параметрам
./gradlew run --args="--help"
```

### Параметры командной строки

| Параметр | Описание |
| --- | --- |
| `<input.jar>` или `-i, --input <path>` | Путь к анализируемому `.jar`-файлу (обязательный). |
| `[output.json]` или `-o, --output <path>` | Путь для сохранения JSON-отчёта (по умолчанию `<имя-jar>-report.json` в текущей директории). |
| `-a, --all-classes` | Вывести в консоль таблицу по всем проанализированным классам (по умолчанию для JAR с более чем 25 классами в консоль выводится топ-10 по ABC, а полный список сохраняется в JSON). |
| `-h, --help` | Показать справку и завершить работу. |

## Возможности программы и вычисляемые метрики

1. **Максимальная глубина наследования (`maxInheritanceDepth`)** и **средняя глубина наследования (`averageInheritanceDepth`)**
   - Учитывается наследование между классами внутри анализируемого JAR.
   - Если родительский класс отсутствует в JAR (например, `java.lang.Object`, `java.lang.Enum`, `java.lang.Record` или класс внешней библиотеки), наследник считается корневым с глубиной `0`.
2. **Метрика ABC (`abc`)** — по каждому классу и для проекта целиком (`ABC = sqrt(A² + B² + C²)`):
   - **A (Assignments)**: инструкции записи в локальные переменные (`ISTORE`, `LSTORE`, `FSTORE`, `DSTORE`, `ASTORE`, включая сокращённые `*_0..*_3` и расширенные `*_W`). Инструкция `IINC` не учитывается.
   - **B (Branches)**: инструкции вызова методов (`INVOKEVIRTUAL`, `INVOKESTATIC`, `INVOKESPECIAL`, `INVOKEINTERFACE`, `INVOKEDYNAMIC`).
   - **C (Conditions)**: условные переходы (`IF*`, `IFNULL`, `IFNONNULL`), а также `TABLESWITCH` и `LOOKUPSWITCH` (каждый `switch` считается за 1 операцию; безусловный `GOTO` не учитывается).
   - Учитываются все методы с байткодом, включая конструкторы (`<init>`) и статические инициализаторы (`<clinit>`).
3. **Среднее количество переопределённых методов (`averageOverriddenMethods`)**
   - Учитываются методы класса, переопределяющие методы суперклассов или реализующие методы интерфейсов среди предков, доступных в анализируемом JAR (включая ковариантные возвращаемые типы и с учётом правил видимости для package-private методов).
   - Исключаются перегрузки (отличающиеся списком параметров), конструкторы, статические, приватные, `synthetic` и `bridge`-методы.
4. **Среднее количество полей в классе (`averageFieldsPerClass`)**
   - Учитываются все непосредственно объявленные в классе поля: статические, нестатические и сгенерированные компилятором (например, `$VALUES`, `this$0`, `$$delegate_0`).

### Правила фильтрации типов

- Анализируются все обычные классы JAR, включая абстрактные классы, `enum` и `record`.
- Интерфейсы (включая аннотации `@interface`) индексируются для определения реализованных/переопределённых методов, но не включаются в расчёт средних метрик по классам.
- `module-info.class`, `package-info.class` и записи внутри `META-INF/` пропускаются.
- При ошибках аргументов, отсутствии/повреждении JAR, битом `.class`-файле или невозможности записать отчёт программа выводит понятное сообщение в `stderr` и завершается с ненулевым кодом возврата.

## Формат JSON-отчёта

Отчёт сохраняется в UTF-8 и содержит общую сводку (`summary`) и отсортированный по имени список метрик по каждому классу (`classes`):

```json
{
  "jarFile": "sample.jar",
  "summary": {
    "analyzedClassCount": 8,
    "interfaceCount": 2,
    "maxInheritanceDepth": 1,
    "averageInheritanceDepth": 0.625,
    "abc": {
      "assignments": 6,
      "branches": 35,
      "conditions": 7,
      "score": 36.193922141707716
    },
    "averageOverriddenMethods": 0.75,
    "averageFieldsPerClass": 0.875
  },
  "classes": [
    {
      "className": "Point",
      "superClassName": "X",
      "inheritanceDepth": 1,
      "overriddenMethodsCount": 1,
      "fieldCount": 1,
      "abc": {
        "assignments": 0,
        "branches": 1,
        "conditions": 0,
        "score": 1.0
      }
    }
  ]
}
```

## Готовые JSON-отчёты по примерам из `src/main/resources`

| JAR-файл | Классов | Интерфейсов | Max глубина | Avg глубина | Avg переопр. | Avg полей | Project ABC (A / B / C) | Отчёт |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | --- | --- |
| `sample.jar` | 8 | 2 | 1 | 0.6250 | 0.7500 | 0.8750 | 36.1939 (6 / 35 / 7) | `reports/sample-report.json` |
| `fescar.jar` | 275 | 55 | 4 | 0.5273 | 1.2364 | 3.1273 | 7689.8324 (1655 / 7436 / 1049) | `reports/fescar-report.json` |
| `guava.jar` | 6375 | 245 | 6 | 0.8461 | 1.0097 | 1.8193 | 189271.9748 (37675 / 185025 / 13047) | `reports/guava-report.json` |
