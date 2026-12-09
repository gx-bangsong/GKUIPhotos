test ! -e ui-evidence.zip || { echo "ui-evidence.zip already exists"; exit 1; }
touch ui-evidence.zip
git fetch origin 88d240169f44f77a14f72e46f862c2b2fd17a772 && git cat-file blob 88d240169f44f77a14f72e46f862c2b2fd17a772 >> ui-evidence.zip
git fetch origin 173ea740190c70e40315dc102d0aad92369c0cfe && git cat-file blob 173ea740190c70e40315dc102d0aad92369c0cfe >> ui-evidence.zip
git fetch origin e7aff00c751ab95e7e227d3fa08a31b933918902 && git cat-file blob e7aff00c751ab95e7e227d3fa08a31b933918902 >> ui-evidence.zip
git fetch origin 935b21e7310dd489ad003f03ee8a7e5caf896aad && git cat-file blob 935b21e7310dd489ad003f03ee8a7e5caf896aad >> ui-evidence.zip
git fetch origin 25f66812ba43909839682e6d4f74eebca28f491a && git cat-file blob 25f66812ba43909839682e6d4f74eebca28f491a >> ui-evidence.zip
git fetch origin 08ed87889494bf1bbc4d7356f817c182c15314a0 && git cat-file blob 08ed87889494bf1bbc4d7356f817c182c15314a0 >> ui-evidence.zip
git fetch origin e25e7e143ad7778b0ac34fee16a845251ed533a6 && git cat-file blob e25e7e143ad7778b0ac34fee16a845251ed533a6 >> ui-evidence.zip
git fetch origin 8e93435d2be13480c2a42f10f477e0aded7ce186 && git cat-file blob 8e93435d2be13480c2a42f10f477e0aded7ce186 >> ui-evidence.zip
git fetch origin cc0c7cac78a10e0224ba29ffb0340ecf15f3bd52 && git cat-file blob cc0c7cac78a10e0224ba29ffb0340ecf15f3bd52 >> ui-evidence.zip
git fetch origin 46b5fc970f656826396d401f04c0fb5ce0329fa1 && git cat-file blob 46b5fc970f656826396d401f04c0fb5ce0329fa1 >> ui-evidence.zip
git fetch origin ceacac700ee032bb80522ef463026248d01ecd48 && git cat-file blob ceacac700ee032bb80522ef463026248d01ecd48 >> ui-evidence.zip
git fetch origin 7c94395bb320171f105616812f0c478565f9e099 && git cat-file blob 7c94395bb320171f105616812f0c478565f9e099 >> ui-evidence.zip
git fetch origin 15997e7ffb83d657636175f0e03b579b577af01d && git cat-file blob 15997e7ffb83d657636175f0e03b579b577af01d >> ui-evidence.zip
git fetch origin 195478f3c9edfcac3e5cb6ce87a5289e4c05e502 && git cat-file blob 195478f3c9edfcac3e5cb6ce87a5289e4c05e502 >> ui-evidence.zip
git fetch origin fe3c6e28c32685b054d81aff0beb23272a71b609 && git cat-file blob fe3c6e28c32685b054d81aff0beb23272a71b609 >> ui-evidence.zip
git fetch origin eac85d30d9643a89b20ab39fe7c6276f941c444a && git cat-file blob eac85d30d9643a89b20ab39fe7c6276f941c444a >> ui-evidence.zip
git fetch origin bbbce9227dbaaf3afcdfd1ec599b92e3bedbe4e7 && git cat-file blob bbbce9227dbaaf3afcdfd1ec599b92e3bedbe4e7 >> ui-evidence.zip
git fetch origin 1cc4f21775dc30f65232efcc1b27d459eecdd650 && git cat-file blob 1cc4f21775dc30f65232efcc1b27d459eecdd650 >> ui-evidence.zip
git fetch origin bbde20bfaaf7cb58e29b1f4939f8e51084f6980a && git cat-file blob bbde20bfaaf7cb58e29b1f4939f8e51084f6980a >> ui-evidence.zip
git fetch origin 5d323dcf23b64e28b03b0168581f21ab03ca70e8 && git cat-file blob 5d323dcf23b64e28b03b0168581f21ab03ca70e8 >> ui-evidence.zip
git fetch origin 61cf483c8e04787937f80d62e907fdb0e9b65dd7 && git cat-file blob 61cf483c8e04787937f80d62e907fdb0e9b65dd7 >> ui-evidence.zip
git fetch origin 61bb5eb4d8abe1fa5bcf67c063b63e241c30b3ed && git cat-file blob 61bb5eb4d8abe1fa5bcf67c063b63e241c30b3ed >> ui-evidence.zip
git fetch origin 71b3b7e7b9a3a16665b6d1f6e997b1dd5cec049d && git cat-file blob 71b3b7e7b9a3a16665b6d1f6e997b1dd5cec049d >> ui-evidence.zip
echo 'cee0cb9bf56a3a801c204fce442f29942750494ab455719e4ac740f169ce6176  ui-evidence.zip' | sha256sum -c -
