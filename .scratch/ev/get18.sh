test ! -e ui-evidence.zip || { echo "ui-evidence.zip already exists"; exit 1; }
touch ui-evidence.zip
git fetch origin edcdfbf5a54e57696d6c9af1ce100e947fcb2cac && git cat-file blob edcdfbf5a54e57696d6c9af1ce100e947fcb2cac >> ui-evidence.zip
git fetch origin f13d1f851bb7a340baa7b508e9cb59941641d7c6 && git cat-file blob f13d1f851bb7a340baa7b508e9cb59941641d7c6 >> ui-evidence.zip
git fetch origin c408527328ed62e3718acfe58fc326d39e8eb9a3 && git cat-file blob c408527328ed62e3718acfe58fc326d39e8eb9a3 >> ui-evidence.zip
git fetch origin 5ae15c5a0e094afafbe33dbcd7d14c2363732363 && git cat-file blob 5ae15c5a0e094afafbe33dbcd7d14c2363732363 >> ui-evidence.zip
git fetch origin 785f32f76be1cb61c3627f4c18fd82a27bb7f00b && git cat-file blob 785f32f76be1cb61c3627f4c18fd82a27bb7f00b >> ui-evidence.zip
git fetch origin 23bfd4d3c049bacbf73a1c82f5abab214b06b07f && git cat-file blob 23bfd4d3c049bacbf73a1c82f5abab214b06b07f >> ui-evidence.zip
git fetch origin 2c7a110ae2b7d55c3d391fbded929fd0f7151d60 && git cat-file blob 2c7a110ae2b7d55c3d391fbded929fd0f7151d60 >> ui-evidence.zip
git fetch origin 694a232776060315077e9172dfedea2da8bae8a7 && git cat-file blob 694a232776060315077e9172dfedea2da8bae8a7 >> ui-evidence.zip
git fetch origin f83cea229ed11556faf359858213ae5527341e74 && git cat-file blob f83cea229ed11556faf359858213ae5527341e74 >> ui-evidence.zip
git fetch origin a6b2a34a14d8dd359da1f7bfccc44409fcd54d8d && git cat-file blob a6b2a34a14d8dd359da1f7bfccc44409fcd54d8d >> ui-evidence.zip
git fetch origin 5da8b587aa3af03253be5f83057276ad7dbad273 && git cat-file blob 5da8b587aa3af03253be5f83057276ad7dbad273 >> ui-evidence.zip
git fetch origin c370e20f3dd919529dda98a0042a3ec6f908358a && git cat-file blob c370e20f3dd919529dda98a0042a3ec6f908358a >> ui-evidence.zip
git fetch origin 2fb4f5159f227dc9eae8ca36bd8e8e933546985c && git cat-file blob 2fb4f5159f227dc9eae8ca36bd8e8e933546985c >> ui-evidence.zip
git fetch origin b6199cb78f25862d7554a89b2823f45209ef9cb8 && git cat-file blob b6199cb78f25862d7554a89b2823f45209ef9cb8 >> ui-evidence.zip
git fetch origin 5f2cd953b074a2f5e7b49391b03050791505f2b8 && git cat-file blob 5f2cd953b074a2f5e7b49391b03050791505f2b8 >> ui-evidence.zip
git fetch origin 9948eb7ebde93335aa6d2f27ee095b4ac8e1ce16 && git cat-file blob 9948eb7ebde93335aa6d2f27ee095b4ac8e1ce16 >> ui-evidence.zip
git fetch origin c3fdc83142326c98f3120147e8d5580388b098a2 && git cat-file blob c3fdc83142326c98f3120147e8d5580388b098a2 >> ui-evidence.zip
git fetch origin eee3c846eaa70301a4a2d2233e023c1fc1d80df5 && git cat-file blob eee3c846eaa70301a4a2d2233e023c1fc1d80df5 >> ui-evidence.zip
git fetch origin 21f544a566fe05f0d492615a1153db4a513ab231 && git cat-file blob 21f544a566fe05f0d492615a1153db4a513ab231 >> ui-evidence.zip
git fetch origin 22e44ac0d0c992fc96420d20b60cef1009dd734b && git cat-file blob 22e44ac0d0c992fc96420d20b60cef1009dd734b >> ui-evidence.zip
git fetch origin 345b64afaddb22cdc7e285262537f2ed7419c207 && git cat-file blob 345b64afaddb22cdc7e285262537f2ed7419c207 >> ui-evidence.zip
git fetch origin 8addfb0c9e33ac6efc78df7d6d0ace45057651fa && git cat-file blob 8addfb0c9e33ac6efc78df7d6d0ace45057651fa >> ui-evidence.zip
echo 'e89b4c0ef32183ea5e4f55e50cb9b8a8b2ef25970fa03bbd9351f500e5707476  ui-evidence.zip' | sha256sum -c -
