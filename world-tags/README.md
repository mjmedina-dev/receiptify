# World price tags for testing

Mock tags in the style of supermarkets in 32 countries. Prices are made up. Open a picture on the computer and scan it with the phone. Set the country in the app to the tag's country first.

- `index.html` pick a country and see only its tags, with the correct answers hidden under each
- one folder per country, named as in the app. Tags in bad conditions (dark, blurry, glare, curled, tilted, covered, scratched, flickering) are in their country's folder too
- `Philippines/` also has four sheets with many tags each
- `answers.json` the right brand, product and price for each
- `make_world_tags.py` builds them all again
- `pages.py` rebuilds `index.html` only
