# アーキテクチャと品質チェック

コードの構造と書き方のルールは、レビューではなく機械的なチェックで守ります。ルールに反したコードは CI が落ちるので、main に入りません。

## バックエンドのパッケージ構成

```
com.example.backend
├── BackendApplication.java        起動クラスと全体設定
├── shared/                        全機能で共有する部品 (どの機能にも依存しない)。権限のアノテーションは shared/application
└── <group>/                       関係の深い機能をまとめたグループ (下の表)
    └── <feature>/                 機能ごとのパッケージ (例: platform/identity, servicedesk/request)
        ├── web/                   HTTP: Controller、リクエスト / レスポンスの型
        ├── application/           ユースケース、トランザクション境界
        ├── domain/                業務モデル (Spring・DB・HTTP に依存しない Java)
        └── infrastructure/        JDBC など外部とのやり取り
```

機能は次のグループに分けます。グループの間の依存も一方向で、表の上のグループは下のグループに依存しません (`platform` がいちばん下)。フロントエンドも同じグループ名 (ケバブケース) で `src/features/<group>/<feature>/` に置きます。

| グループ | 内容 | バックエンドの機能 | フロントエンドの機能 |
| --- | --- | --- | --- |
| `analytics` | 分析と監査 | report, csvexport, worklog, audit | report, work-log, audit-log |
| `integration` | 自動化と連携 | automation, notification, intake | (画面はサービスの設定にある) |
| `alerting` | 当番とアラート | oncall, alert | on-call, alert |
| `itsm` | 変更・問題・重大インシデント | change, problem, majorincident, affectedservice | change, problem, major-incident |
| `servicedesk` / `service-desk` | 依頼の受付と対応 | request, requestmove, approver, commentedit, onbehalf, replytemplate, stafffield, task, triage, routing, bulk, link, savedfilter, requestarticle, satisfaction, slametric, slagoal, intakeservice | request, queue, portal, approver, on-behalf, reply-template, staff-field, task, triage |
| `selfservice` / `self-service` | ナレッジ、ヘルプセンター、お知らせ | knowledge, helpcenter, announcement | knowledge, help-center, announcement |
| `configuration` | サービス、契約、資産 | servicecatalog, contract, asset | service-catalog, contract, asset |
| `platform` | 利用者、組織、主管部、サービス、チーム、ワークフロー、ブランド、AI アシスタント | identity, organization, department, itService, team, workflow, branding | auth, user-admin, organization, department, itService, it-service-admin, team, branding, assistant |

機能を足すときは、内容の合うグループに置きます。合うグループがなければグループを足し、この表に書きます。

依存の向きは `web → application → domain ← infrastructure` です。`infrastructure` は `application` が定義するインターフェースを実装してもかまいません。

`ArchitectureTest` (ArchUnit) が以下を検査します。

| ルール | 内容 |
| --- | --- |
| レイヤー | `web` と `infrastructure` はどのレイヤーからも参照されない。`application` は `web`、`infrastructure` と、他の機能の `application` からのみ、`domain` は他の3レイヤーから参照される (同じレイヤー同士の参照は許す) |
| domain の純粋さ | `domain` は Spring、Servlet、JDBC に依存しない |
| HTTP は web のみ | `org.springframework.web`、`org.springframework.http`、`jakarta.servlet` は `web` だけが使う |
| SQL は infrastructure のみ | `org.springframework.jdbc`、`java.sql`、`javax.sql` は `infrastructure` だけが使う |
| トランザクション | `@Transactional` は `application` だけに付ける |
| 権限 | `application` の `@Service` の public メソッドは、クラスかメソッドに `@AdminOnly`・`@StaffOnly`・`@SignedIn`・`@MailGatewayOnly`・`@Anyone` (`shared/application`) のどれかが必要。`@Anyone` はサインインしていない人も呼べる (招待のリンクなど)。`@PreAuthorize` を直接書けるのはこれらの定義だけ |
| web から application へ | `web` が使える `application` の Bean は `@Service` だけ。`@Component` には権限のアノテーションが無いので、コントローラから呼ぶと権限の確認を飛ばしてしまう |
| サービスの呼び出し | `@Service` の public でないメソッドは、そのクラスの中からだけ呼ぶ。ほかの Bean が持つのは Spring のプロキシで、public でない呼び出しは本体に届かない。共有する処理は `@Component` に移す |
| 配置 | `@RestController` は `web` に置き、名前は `...Controller`。`@Repository` は `infrastructure` に置く |
| グループと機能 | 機能のクラスは `<group>.<feature>.<layer>` (`web`・`application`・`domain`・`infrastructure`) に置く (`shared` と起動クラスを除く) |
| 機能間 | 機能パッケージ同士とグループ同士に循環依存がない。他の機能の `web` と `infrastructure` は参照しない |
| 機能の大きさ | 1 つの機能のクラス (入れ子のクラスと `package-info` を除く) は 100 個まで。超える前に機能を分ける |
| shared | `shared` はどの機能にも依存しない |
| 戻り値 | `application` のパッケージには `package-info.java` で `@CheckReturnValue` (Error Prone) を付ける。ユースケースやポートの戻り値を捨てるとコンパイルが失敗する。捨ててよい戻り値のメソッドには `@CanIgnoreReturnValue` を付け、呼び出し側が使わない戻り値はメソッドを `void` にする |
| 書き方 | フィールドインジェクション、`System.out`/`System.err`、汎用例外の throw、`java.util.logging`、`java.util.Date`/`Calendar`/`java.sql.Timestamp`、public な非 final フィールドを禁止 |

## バックエンドのその他のチェック

- **Spotless** (palantir-java-format): フォーマット。`./mvnw spotless:apply` で自動修正。
- **javac `-Xlint:all -Werror`**: コンパイラ警告はすべてエラー。ただし `processing` (アノテーション処理) と `serial` (シリアライズ) の警告は `-Xlint:-processing -Xlint:-serial` で外している。
- **Error Prone**: よくあるバグのパターンを検出。
- **NullAway** (JSpecify): `com.example.backend` 配下はすべて非 null が既定。null になりうる値には `org.jspecify.annotations.Nullable` を付ける。
- **テスト用の JVM**: Mockito のエージェントは `-javaagent` で起動時に読み込み、`-XX:-EnableDynamicAgentLoading` で実行中のエージェントの読み込みを禁止する (JDK が将来禁止する動作で、警告が出るため)。Mockito がブートクラスパスに追加することによる CDS の警告を避けるため `-Xshare:off`。Testcontainers が使う JNA にネイティブアクセスを許可するため `--enable-native-access=ALL-UNNAMED`。
- **DB スキーマのテスト** (`DatabaseSchemaTest`): マイグレーションを適用した DB を調べ、すべての外部キーにその列で始まる索引があること、名前が `_is_known` で終わる CHECK 制約の値が対応する Java の enum (履歴の種類は `ActivityChange` の実装) と一致することを検査する。`_is_known` の制約を増やしたらテストの対応表に足す。
- **ミューテーションテスト** (PIT): `./mvnw test-compile pitest:mutationCoverage`。コードを少しずつ書き換えた版 (ミュータント) を作り、テストが失敗するかを確かめる。生き残ったミュータントが 1 つでもあれば失敗する (`maxSurviving` 0。`mutationThreshold` 100 だけでは割合が丸められ、ミュータントが 200 を超えると 1 つの生き残りを見逃すため併用する)。レポートは `target/pit-reports/index.html`。
  - 所要時間の大半は、クラスごとに起動するテスト用の JVM (minion) で Spring のコンテキストとコンテナを立ち上げる時間 (手元で 1 クラスあたり約 10 秒)。すべてを解析すると CI でおよそ 30 分かかるので、ジョブの制限時間は 60 分にしている。
  - CI では、重いので、ふだんの pull request と main への push では解析しない (ユーザーの指示、2026-12-03)。CI を手動で起動 (`workflow_dispatch`) したときはすべてのクラスを、ラベル `mutation-testing` を付けた pull request では変更内容から決めた範囲を解析する (`scripts/mutation-scope.mjs`、判断の結果はジョブの Summary に出る)。フェーズの完了時の点検で手動で起動する。ラベルを付けた pull request では、変わった本番コードのクラスと、テストが変わったクラス (`FooTest` なら `Foo`) を含む機能 (`com.example.backend.<グループ>.<機能>` のパッケージ。`shared` は 1 つの機能とみなす) のクラスをすべて解析する。呼び出し側だけを変えて、変えていない同じ機能のクラスのミュータントが生き残るようになることがあるため (8-5 で、戻り値を使わなくなった `JdbcAutomationRules.delete` を PR の解析が見逃した)。どちらも無ければ (フロントエンドやドキュメント、`src/main/resources` だけの変更など) 解析しない。`pom.xml` や Maven Wrapper が変わったとき、テストを消したときはすべてを解析する。範囲を絞った解析で PIT が「ミュータントが無い」と警告しないよう、ミュータントを必ず持つ `shared.domain.Text` を常に対象に含める。範囲外のクラスで生き残るミュータント (共有のテスト部品の変更で検出が弱まったなど) は、フェーズの区切りのすべてのクラスの解析で見つかる。解析は機能ごとのジョブに分けて並列に動かす (すべてのときは機能の数だけ、pull request では変わった機能の数だけ)。1 つのジョブですべてを解析すると 60 分の制限を超え、main の解析が取り消され続けていたため (8-4 から 9-3 まで)。クラスが 60 (`MOST_CLASSES_IN_ONE_SHARD`) を超える機能 (いまは `servicedesk.request`) は、レイヤー (`servicedesk.request.domain` など) ごとのジョブに分ける。`request` の 161 クラスを 1 つのジョブで解析すると 30 分を超え、`request` に触れるすべての pull request の待ち時間を決めていたため。解析のジョブは `backend` のジョブの後に動く。`backend` が Maven のキャッシュに PIT のプラグインまで入れて保存し、解析のジョブはそれを戻すだけにする。依存が変わってキャッシュが空のとき、10 を超える解析のジョブが同時に Maven Central から取りに行き、429 (Too Many Requests) で落ちていたため (7・9・11 の点検で記録)。
  - 手元で範囲を絞るには `-DtargetClasses=com.example.backend.foo.bar.Baz,'com.example.backend.foo.bar.Baz$*'` を付ける (既定の対象 `com.example.backend.*` は `pom.xml` のプロパティ `targetClasses`)。
  - 対象は `BackendApplication` と `*Configuration` 以外のすべてのクラス。Spring のコンテキストは JVM の中で 1 度しか起動しないため、起動時にだけ動く設定クラスは最初のテストでしか検証されず、正しく測れないので外している。解析の範囲を決める `scripts/mutation-scope.mjs` は、外すクラスを `pom.xml` の `excludedClasses` から読み、外したクラスだけのジョブを作らない。
  - 時間切れ (`TIMED_OUT`) のミュータントも CI では失敗になる (PIT が警告を出すため)。条件を反転すると終わらなくなるループ (`for (d = start; !d.isAfter(end); d = d.plusDays(1))` など) は、範囲のストリーム (`datesUntil` など) で書く。
  - 時間切れの判定には `timeoutConstant` 20 秒を足している。minion は最初のテストで Spring のコンテキストを起動するので、負荷の高い CI では既定の 4 秒では終わるテストまで時間切れになった (5-2 の CI で `RequestNotifier` のミュータントが時間切れになった。手元では 1 秒以内に倒れる)。
  - ミュータントが生き残ったら、まずテストの穴を埋める。書き換えても振る舞いが変わらない (等価な) ミュータントは、多くの場合そのコードが不要なことを示すので、コードを消すか単純にする。それでも残る場合は除外を足さずにユーザーに相談する。

## フロントエンドの構成

```
src/
├── main.ts              エントリポイント
├── app/                 アプリ全体: ルート部品、ルーター、メニュー、マニュアル、用語集、i18n、Query の設定
├── features/<group>/<name>/  グループ (バックエンドと同じ分け方) の中の機能ごと。画面、部品、API 呼び出し、文言、ルートをすべてこの中に置く
│   └── index.ts         他の機能と app に公開するもの (ルート、文言、フックなど)
└── shared/              UI 部品 (読み込み中・エラー表示の QueryState など)、API クライアント、共通の文言
```

`dependency-cruiser` (`.dependency-cruiser.mjs`) が以下を検査します。

- 循環 import、どこからも import されないファイル、解決できない import
- `package.json` にないパッケージ、アプリのコードからの devDependencies やテストコードの import
- `shared` から `features` / `app` への import、`features` から `app` への import
- 他の feature と `app` からは、feature の `index.ts` だけを import できる (中のファイルを直接 import しない)
- feature はグループの中 (`src/features/<group>/<feature>/`) に置く。`src/features/` やグループの直下にファイルを置かない

## フロントエンドのその他のチェック

- **Prettier**: フォーマット。`npm run format` で自動修正。
- **ESLint**: typescript-eslint の strict-type-checked と stylistic-type-checked、eslint-plugin-vue の recommended。警告も 0 件でなければ失敗。`QueryClient.clear()` は禁止 (表示中の `useQuery` がキャッシュから切り離され、ログアウト後も前の利用者の情報を表示し続けるため。`removeQueries` を使う)。
- **vue-tsc**: 型チェック (`noUncheckedIndexedAccess` 有効)。
- **knip**: 使われていないファイル、export、依存パッケージ。
- **文言のテスト** (`src/app/__tests__/messages.spec.ts`): コードが参照する i18n キーがすべて定義されていること、定義したキーがすべて使われていること。`` t(`prefix.${x}`) `` のような動的なキーは、その接頭辞で始まるキーを使用中とみなす。
- **npm**: `.npmrc` の `engine-strict` で Node.js のバージョン違いを拒否。依存のインストールスクリプトは `package.json` の `allowScripts` で明示的に許可したものだけ。CI で `npm audit` (low 以上で失敗)。

## E2E

`frontend/e2e/` の Playwright のテストを、compose で起動したアプリ全体に対して実行します。`e2e/fixtures.ts` の `page` は、ブラウザのコンソールのエラーと警告、ページのエラー、4xx / 5xx の応答を集め、1 件でもあればテストを失敗させます。

## リポジトリ全体のチェック

- **コメントの禁止** (`scripts/check-no-comments.mjs`): Git で管理しているファイルと、まだ追加していない (無視されていない) ファイルのコメントを検出して失敗する。例外は、動作に必要なもの (`/// <reference>`、シェバン、Dockerfile の `# syntax=`) と、コードからは読み取れない外部の事情を書いた 1 行のコメントで `external:` で始まるもの。生成物や外部から取り込んだもの (`.claude/`、`mvnw`、`package-lock.json`) と、変更できない適用済みのマイグレーション (`V1__init.sql`) は対象外。知らない種類のファイルがあると失敗するので、ファイルの種類を増やしたらスクリプトに追加する。文字列と、JavaScript・TypeScript の正規表現リテラルの中の `//` はコメントとみなさない。読み取りの処理は `scripts/comments.mjs` にあり、`node --test scripts/comments.test.mjs` で検査する (CI の Repository rules で実行)。
- **適用済みのマイグレーションの保護** (`scripts/check-migrations.mjs`): main (main の上では 1 つ前のコミット) との差分で、適用済みの `V*.sql` の変更・削除と、新しいマイグレーションの名前の誤り・番号の重複・適用済みの最大より小さい番号を検出して失敗する。CI のテスト用 DB は毎回空から作るので、Flyway のチェックサム検査ではこれらを見つけられない。判定の処理は `scripts/migrations.mjs` にあり、`node --test scripts/migrations.test.mjs` で検査する (CI の Repository rules で実行)。
- **列挙の食い違いの検出** (`scripts/check-enum-sync.mjs`): フロントエンドの一覧 (`z.enum([...])` と `[...] as const`) のうち、バックエンドの enum の定数と半分以上が重なるものを、その enum を写したものとみなし、enum の定数が欠けていれば失敗する。バックエンドに値を足してフロントエンドに足し忘れると、zod の検査で画面が読み込めなくなるため。画面だけの値 (逆向きのリンクなど) を足すのはかまわない。判定の処理は `scripts/enum-sync.mjs` にあり、`node --test scripts/enum-sync.test.mjs` で検査する (CI の Repository rules で実行)。
- **アップロードの上限の検出** (`scripts/check-upload-limits.mjs`): コントローラのうち、本文に `MultipartFile`・`@RequestBody byte[]`・`InputStream` を受け取る `POST`・`PUT`・`PATCH` のパスを集め、`frontend/nginx.conf` でそのパスに当たる `location` (完全一致を先に、次に正規表現) に `client_max_body_size` がなければ失敗する。nginx の既定の上限は 1 MB で、手元の開発 (Vite) では通るのに Docker の構成だけで 413 になるため。判定の処理は `scripts/upload-limits.mjs` にあり、`node --test scripts/upload-limits.test.mjs` で検査する (CI の Repository rules で実行)。
- **監査ログの項目名の検出** (`scripts/check-audit-fields.mjs`): バックエンドの `new SettingChange("<項目>"` の項目名を集め、`frontend/src/features/analytics/audit-log/messages.ts` の `auditLog.fields` に表示名がなければ失敗する。表示名がないと監査ログの画面が vue-i18n の警告を出し、項目名がそのまま出るため。判定の処理は `scripts/audit-fields.mjs` にあり、`node --test scripts/audit-fields.test.mjs` で検査する (CI の Repository rules で実行)。
- **表の持ち主の検査** (`scripts/check-table-ownership.mjs`): `INSERT INTO` で行を足す機能をその表の持ち主とし、1 つの表に持ち主が複数あれば失敗する。ほかの機能の SQL がその表を使う (`FROM`・`JOIN`・`UPDATE`) なら、その機能は持ち主の機能を Java で import していなければならない。SQL で他の機能の表を直接読むと、ArchUnit の循環の検査から見えない依存ができるため。依頼の番号の採番 (`request` が `itService` の `services` の連番を進める) のように、依存の向きに沿った利用は許す。機能 (`<グループ>/<機能>/<レイヤー>/`) の外のファイルが表を使っても失敗する (持ち主を決められず、検査が素通りになるため)。判定の処理は `scripts/table-ownership.mjs` にあり、`scripts/table-ownership.test.mjs` で検査する (CI の Repository rules で実行)。
- **DB の設計書の検査** (`scripts/check-db-docs.mjs`): DB の設計書 (`docs/db/`) は表をドメインに分け、ドメインごとに 1 つのファイル (`docs/db/<ドメイン>.md`) に論理設計 (前半) と物理設計 (後半の `## 物理設計` の節) を置き、目次を `docs/db/README.md` に置く。ドメインはバックエンドの機能のグループと同じで、設計書がグループごとに 1 つずつあり、それ以外のファイルやフォルダがないことを確かめる。表は、その表に行を足す (`INSERT INTO`) 機能のグループのドメインに書く (持ち主は `scripts/table-ownership.mjs` と同じ方法で決める)。どのドメインにも無い表と、持ち主のグループと違うドメインに書いた表があれば失敗する。設計書がマイグレーションと合っているかも検査する。マイグレーションを使い捨ての PostgreSQL に適用したカタログ (`scripts/db-schema.mjs`、Docker が必要) と比べ、論理設計に実体のない表・属性のない列や、DB にない実体・属性があれば失敗する。物理設計の節、論理設計の主題領域ごとの ER 図 (mermaid、ほかのドメインの表に `[ドメイン]` を付ける)、目次の「ドメインの一覧」から後ろ (ドメインの間の参照の図と表の一覧) はカタログと論理設計の論理名から生成するので、内容が生成結果と違えば失敗する。`--write` を付けると生成する部分を書き直す。論理設計の文章 (実体と属性の説明) は手で書く。判定と生成の処理は `scripts/db-docs.mjs` にあり、`scripts/db-docs.test.mjs` で検査する (CI の Repository rules で実行)。
- **CI の構成の検査** (`scripts/check-ci-workflow.mjs`): `.github/workflows/ci.yml` で、`CI passed` の `needs` にほかのすべてのジョブがあること (ないジョブは落ちてもマージを止めない)、`scripts/check-*.mjs` (頼まれたときだけ使う `check-floorplan.mjs` を除く) を CI が実行し、CLAUDE.md と README.md のコミット前のチェックに書いてあること、Maven のキャッシュを使うジョブが `backend` の後に動くことを検査する。検査スクリプトのテストは `node --test scripts/*.test.mjs` で、足したものも自動で実行される。判定の処理は `scripts/ci-workflow.mjs` にあり、`scripts/ci-workflow.test.mjs` で検査する (CI の Repository rules で実行)。
- **ロードマップの検査** (`scripts/check-roadmap.mjs`): フェーズの表の状態と、「進行中・予定の作業」の小フェーズのチェックが食い違っていれば失敗する。判定の処理は `scripts/roadmap.mjs`。
- **開発用データの順序の検査** (`scripts/check-dev-data-order.mjs`): 開発用データの `R__dev_*.sql` が、名前の順で後に流れるファイルが行を足す表を使っていれば失敗する。判定の処理は `scripts/dev-data-order.mjs`。
- **画面の幅の検査の対象** (`scripts/check-layout-pages.mjs`): サインインして引数なしで開ける画面が、すべて `frontend/e2e/layout.spec.ts` で開かれていなければ失敗する。画面は `frontend/src/app/router.ts` と各機能の `routes.ts` から読む。判定の処理は `scripts/layout-pages.mjs` にあり、テストはすべての `routes.ts` を読めているかも確かめる (ディレクトリの構成を変えたときに検査が素通りにならないように)。
- **見えない文字の検査** (`scripts/check-invisible-characters.mjs`): BOM やゼロ幅の文字がソースにそのまま入っていれば失敗する。判定の処理は `scripts/invisible-characters.mjs`。
- **廃止した仕組みの語の検査** (`scripts/check-retired-words.mjs`): フェーズ 31 で外した、顧客企業ごとにサービスデスクを分ける仕組みの語と、「サービス」に統一する前の呼び名 (`scripts/retired-words.mjs`) が残っていれば失敗する。適用済みのマイグレーションとロードマップの記録は対象外。
- **製品名の検査** (`scripts/check-product-names.mjs`): ほかの製品やその会社の名前 (スクリプトに base64 で持つ) がリポジトリにあれば失敗する。lock ファイルは対象外。
- **マニュアルの更新の検査** (`scripts/check-manual.mjs`): main との差分で、画面やメニューを変えたり、ロードマップの小フェーズを完了にしたりしたのに、マニュアル (`frontend/src/app/manual-messages.ts`) を変えていなければ失敗する。ファイルの移動と import の書き換えだけの変更は、画面の変更とみなさない。判定の処理は `scripts/manual.mjs`。
- **マニュアルの画面の名前の検査** (`scripts/check-manual-labels.mjs`): マニュアルが「」で囲んだ名前が、どれかの画面の文言にあるかを検出する。`(会社名)` のような括弧は `{name}` のような差し込みにも合う。
- **警告の禁止** (`scripts/fail-on-warnings.sh <コマンド>`): コマンドが成功しても、出力に警告やエラーがあれば失敗する。CI のビルド、テスト、E2E 後のサーバーログに使う。

## アーキテクチャ図

`floorplan/` に [floorplan](https://github.com/haydenschmitty/floorplan) のアーキテクチャ図の元データ (`architecture.json`、`descriptions/`) を置く。図は頼まれたときだけ作り直し、CI では検査しない。`node scripts/check-floorplan.mjs` は、スクリプト内で固定したコミットの floorplan で図を組み立て、部品に入っていないファイルや説明のないファイル・エンドポイント、警告があれば失敗する。図を作り直したときの確認に使う。`--write` を付けると `floorplan/index.html` と DB 設計の `floorplan/db.html` を、`--export` を付けると共有用の `floorplan/public/index.html` と `floorplan/public/db.html` も生成する。DB 設計は `scripts/db-schema.mjs` がマイグレーションを使い捨ての PostgreSQL (compose.yaml と同じイメージ) に番号順に適用してカタログを読み、`scripts/db-design.mjs` が ER 図 (配置は floorplan に同梱の ELK) と物理設計の表にする。手で書く元データはない。CI は生成が壊れていないことだけを確かめる (図の中身の鮮度は見ない)。

## CI

`.github/workflows/ci.yml` が pull request と main への push で動きます。ミューテーションテストを含めてすべてを解析するときは、手動で起動します (`workflow_dispatch`)。

| ジョブ | 内容 |
| --- | --- |
| Repository rules | `scripts/check-*.mjs` (頼まれたときだけ使う `check-floorplan.mjs` を除く) と、それらの検査スクリプトのテスト。DB 設計のページが生成できること |
| Backend | `./mvnw verify` (Spotless、Error Prone、NullAway、ArchUnit、Testcontainers を使うテスト) |
| Choose what to mutate / Backend mutation testing | `backend` の後に、`./mvnw test-compile pitest:mutationCoverage` を機能ごと (大きな機能はレイヤーごと) のジョブで並列に実行する。手動で起動したときはすべての機能、ラベル `mutation-testing` を付けた pull request では変わったクラスを含む機能だけを解析し、それ以外 (ふだんの pull request と main への push) では解析しない。失敗したときは生き残ったミュータントの場所を注釈で表示 |
| Frontend | `npm ci`、`npm audit`、`npm run check` (format、lint、型チェック、import ルール、未使用コード、テスト、ビルド) |
| End-to-end | `docker compose up --build` で全体を起動し、Playwright の E2E を実行。最後にバックエンドと nginx のログに警告やエラーがないことを確認 |
| CI passed | 上のジョブがすべて成功したときだけ成功。ブランチ保護の必須チェックにはこれを1つ指定する |

Backend、Backend mutation testing、Frontend のジョブは、コマンドを `scripts/fail-on-warnings.sh` 経由で実行し、出力に警告があれば失敗します。End-to-end は、ブラウザのコンソールの警告を `e2e/fixtures.ts` で、サーバーのログの警告を `scripts/fail-on-warnings.sh` で検出します。

依存パッケージ、GitHub Actions、Docker イメージの更新は Dependabot が毎週 PR を作ります。
