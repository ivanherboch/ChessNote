#!/usr/bin/env bash
# « Croâ-croâ » de la grenouille surfeuse (app/src/main/res/raw/frog_croak.wav), tiré d'un vrai enregistrement.
#
# Source : « Edible frogs, sounds. May. The Village of Krzemienica, Łódź Voivodeship, Poland.ogg » (grenouilles
# vertes, Pelophylax esculentus), par WrS.tm.pl, Wikimedia Commons, DOMAINE PUBLIC (aucune attribution requise) :
# https://commons.wikimedia.org/wiki/File:Edible_frogs,_sounds._May._The_Village_of_Krzemienica,_%C5%81%C3%B3d%C5%BA_Voivodeship,_Poland.ogg
#
# Préparation : un double coassement bien isolé (2,00 s → 3,06 s), en mono 22 050 Hz ; grondement du vent coupé
# (passe-haut 380 Hz), souffle atténué (passe-bas 7,5 kHz, débruitage léger), fondus sans clic, crête à −1,7 dBFS
# comme les autres bruitages. Usage, depuis la racine du dépôt : scripts/make_frog_croak.sh chemin/vers/source.ogg
set -euo pipefail
src="$1"
ffmpeg -v error -y -ss 2.0 -t 1.06 -i "$src" -ac 1 -ar 22050 -sample_fmt s16 \
  -af "highpass=f=380,highpass=f=380,lowpass=f=7500,afftdn=nr=14:nf=-42,afade=t=in:st=0:d=0.012,afade=t=out:st=0.97:d=0.09,volume=3.28dB" \
  app/src/main/res/raw/frog_croak.wav
echo "frog_croak.wav : $(stat -c %s app/src/main/res/raw/frog_croak.wav) octets"
