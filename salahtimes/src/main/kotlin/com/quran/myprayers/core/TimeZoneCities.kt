package com.quran.myprayers.core

import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin

/**
 * Offline reference city per time zone, from the public-domain IANA zone.tab.
 * Used for the first-launch city, and for the time zone of a searched city: Android's Geocoder
 * does not return one, and the phone's own zone is wrong for a city elsewhere.
 */
object TimeZoneCities {

  data class ZoneCity(
    val countryCode: String,
    val latitude: Double,
    val longitude: Double,
    val timeZoneId: String
  ) {
    val cityName: String get() = timeZoneId.substringAfterLast('/').replace('_', ' ')
  }

  /** Older names some devices still report. */
  private val ALIASES = mapOf(
    "Asia/Calcutta" to "Asia/Kolkata",
    "Asia/Katmandu" to "Asia/Kathmandu",
    "Asia/Rangoon" to "Asia/Yangon",
    "Asia/Saigon" to "Asia/Ho_Chi_Minh",
    "Asia/Dacca" to "Asia/Dhaka",
    "Asia/Istanbul" to "Europe/Istanbul",
    "Asia/Tel_Aviv" to "Asia/Jerusalem",
    "Europe/Kiev" to "Europe/Kyiv",
    "America/Buenos_Aires" to "America/Argentina/Buenos_Aires",
    "America/Indianapolis" to "America/Indiana/Indianapolis"
  )

  fun canonicalId(tzId: String): String =
    ALIASES.entries.firstOrNull { it.key.equals(tzId, ignoreCase = true) }?.value ?: tzId

  fun find(tzId: String): ZoneCity? {
    val id = canonicalId(tzId)
    return CITIES.firstOrNull { it.timeZoneId.equals(id, ignoreCase = true) }
  }

  /** [stateEn] is the English state/province name; only needed for the US, Canada and Australia. */
  fun timeZoneFor(countryCode: String?, stateEn: String?, latitude: Double, longitude: Double): String {
    val country = countryCode?.uppercase()
    if (country == "CN") return "Asia/Shanghai" // one official time nationwide
    stateZone(country, stateEn, latitude, longitude)?.let { return it }
    val inCountry = CITIES.filter { it.countryCode == country }
    val nearest = inCountry.ifEmpty { CITIES }
      .minByOrNull { angularDistance(latitude, longitude, it.latitude, it.longitude) }
      ?: return TimeZone.getDefault().id
    return availableId(nearest.timeZoneId)
  }

  /** An unknown id would silently become GMT, so use the older name on phones that need it. */
  private fun availableId(id: String): String {
    if (TimeZone.getTimeZone(id).id == id) return id
    return ALIASES.entries.firstOrNull { it.value == id }?.key ?: id
  }

  private fun stateZone(country: String?, state: String?, lat: Double, lon: Double): String? = when (country) {
    "US" -> usZone(state, lat, lon)
    "CA" -> when (state) {
      "British Columbia" -> "America/Vancouver"
      "Alberta", "Northwest Territories" -> "America/Edmonton"
      "Saskatchewan" -> "America/Regina"
      "Manitoba" -> "America/Winnipeg"
      "Ontario" -> if (lon < -90.0) "America/Winnipeg" else "America/Toronto"
      "Quebec", "Québec" -> "America/Toronto"
      "New Brunswick", "Nova Scotia", "Prince Edward Island" -> "America/Halifax"
      "Newfoundland and Labrador" -> if (lat > 52.0 && lon < -57.5) "America/Goose_Bay" else "America/St_Johns"
      "Yukon" -> "America/Whitehorse"
      else -> null
    }
    "AU" -> when (state) {
      "New South Wales", "Australian Capital Territory" -> "Australia/Sydney"
      "Victoria" -> "Australia/Melbourne"
      "Queensland" -> "Australia/Brisbane"
      "South Australia" -> "Australia/Adelaide"
      "Western Australia" -> "Australia/Perth"
      "Tasmania" -> "Australia/Hobart"
      "Northern Territory" -> "Australia/Darwin"
      else -> null
    }
    else -> null
  }

  private fun usZone(state: String?, lat: Double, lon: Double): String? {
    val eastern = "America/New_York"
    val central = "America/Chicago"
    val mountain = "America/Denver"
    val pacific = "America/Los_Angeles"
    return when (state) {
      "Connecticut", "Delaware", "District of Columbia", "Washington, D.C.", "Georgia", "Maine", "Maryland",
      "Massachusetts", "New Hampshire", "New Jersey", "New York", "North Carolina", "Ohio", "Pennsylvania",
      "Rhode Island", "South Carolina", "Vermont", "Virginia", "West Virginia" -> eastern
      "Michigan" -> if (lon < -87.6) central else "America/Detroit"
      "Indiana" -> if (lon < -86.9 && (lat > 40.9 || lat < 38.6)) central else "America/Indiana/Indianapolis"
      "Kentucky" -> if (lon < -86.0) central else eastern
      "Tennessee" -> if (lon < -85.2) central else eastern
      "Florida" -> if (lon < -85.1) central else eastern
      "Alabama", "Arkansas", "Illinois", "Iowa", "Kansas", "Louisiana", "Minnesota", "Mississippi", "Missouri",
      "Oklahoma", "Wisconsin" -> central
      "Texas" -> if (lon < -105.0) mountain else central
      "Nebraska", "South Dakota", "North Dakota" -> if (lon < -101.3) mountain else central
      "Colorado", "Montana", "New Mexico", "Utah", "Wyoming" -> mountain
      "Idaho" -> if (lat > 45.5) pacific else "America/Boise"
      "Arizona" -> "America/Phoenix"
      "California", "Nevada", "Oregon", "Washington" -> pacific
      "Hawaii" -> "Pacific/Honolulu"
      "Alaska" -> "America/Anchorage"
      else -> null
    }
  }

  private fun angularDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = PI / 180.0
    val c = sin(lat1 * r) * sin(lat2 * r) + cos(lat1 * r) * cos(lat2 * r) * cos((lon1 - lon2) * r)
    return acos(c.coerceIn(-1.0, 1.0))
  }

  private val CITIES: List<ZoneCity> by lazy {
    DATA.trim().lines().map { line ->
      val (country, lat, lon, zone) = line.split('|')
      ZoneCity(country, lat.toDouble(), lon.toDouble(), zone)
    }
  }

  // country|latitude|longitude|zone
  private const val DATA = """
AD|42.500|1.517|Europe/Andorra
AE|25.300|55.300|Asia/Dubai
AF|34.517|69.200|Asia/Kabul
AG|17.050|-61.800|America/Antigua
AI|18.200|-63.067|America/Anguilla
AL|41.333|19.833|Europe/Tirane
AM|40.183|44.500|Asia/Yerevan
AO|-8.800|13.233|Africa/Luanda
AQ|-77.833|166.600|Antarctica/McMurdo
AQ|-66.283|110.517|Antarctica/Casey
AQ|-68.583|77.967|Antarctica/Davis
AQ|-66.667|140.017|Antarctica/DumontDUrville
AQ|-67.600|62.883|Antarctica/Mawson
AQ|-64.800|-64.100|Antarctica/Palmer
AQ|-67.567|-68.133|Antarctica/Rothera
AQ|-69.006|39.590|Antarctica/Syowa
AQ|-72.011|2.535|Antarctica/Troll
AQ|-78.400|106.900|Antarctica/Vostok
AR|-34.600|-58.450|America/Argentina/Buenos_Aires
AR|-31.400|-64.183|America/Argentina/Cordoba
AR|-24.783|-65.417|America/Argentina/Salta
AR|-24.183|-65.300|America/Argentina/Jujuy
AR|-26.817|-65.217|America/Argentina/Tucuman
AR|-28.467|-65.783|America/Argentina/Catamarca
AR|-29.433|-66.850|America/Argentina/La_Rioja
AR|-31.533|-68.517|America/Argentina/San_Juan
AR|-32.883|-68.817|America/Argentina/Mendoza
AR|-33.317|-66.350|America/Argentina/San_Luis
AR|-51.633|-69.217|America/Argentina/Rio_Gallegos
AR|-54.800|-68.300|America/Argentina/Ushuaia
AS|-14.267|-170.700|Pacific/Pago_Pago
AT|48.217|16.333|Europe/Vienna
AU|-31.550|159.083|Australia/Lord_Howe
AU|-54.500|158.950|Antarctica/Macquarie
AU|-42.883|147.317|Australia/Hobart
AU|-37.817|144.967|Australia/Melbourne
AU|-33.867|151.217|Australia/Sydney
AU|-31.950|141.450|Australia/Broken_Hill
AU|-27.467|153.033|Australia/Brisbane
AU|-20.267|149.000|Australia/Lindeman
AU|-34.917|138.583|Australia/Adelaide
AU|-12.467|130.833|Australia/Darwin
AU|-31.950|115.850|Australia/Perth
AU|-31.717|128.867|Australia/Eucla
AW|12.500|-69.967|America/Aruba
AX|60.100|19.950|Europe/Mariehamn
AZ|40.383|49.850|Asia/Baku
BA|43.867|18.417|Europe/Sarajevo
BB|13.100|-59.617|America/Barbados
BD|23.717|90.417|Asia/Dhaka
BE|50.833|4.333|Europe/Brussels
BF|12.367|-1.517|Africa/Ouagadougou
BG|42.683|23.317|Europe/Sofia
BH|26.383|50.583|Asia/Bahrain
BI|-3.383|29.367|Africa/Bujumbura
BJ|6.483|2.617|Africa/Porto-Novo
BL|17.883|-62.850|America/St_Barthelemy
BM|32.283|-64.767|Atlantic/Bermuda
BN|4.933|114.917|Asia/Brunei
BO|-16.500|-68.150|America/La_Paz
BQ|12.151|-68.277|America/Kralendijk
BR|-3.850|-32.417|America/Noronha
BR|-1.450|-48.483|America/Belem
BR|-3.717|-38.500|America/Fortaleza
BR|-8.050|-34.900|America/Recife
BR|-7.200|-48.200|America/Araguaina
BR|-9.667|-35.717|America/Maceio
BR|-12.983|-38.517|America/Bahia
BR|-23.533|-46.617|America/Sao_Paulo
BR|-20.450|-54.617|America/Campo_Grande
BR|-15.583|-56.083|America/Cuiaba
BR|-2.433|-54.867|America/Santarem
BR|-8.767|-63.900|America/Porto_Velho
BR|2.817|-60.667|America/Boa_Vista
BR|-3.133|-60.017|America/Manaus
BR|-6.667|-69.867|America/Eirunepe
BR|-9.967|-67.800|America/Rio_Branco
BS|25.083|-77.350|America/Nassau
BT|27.467|89.650|Asia/Thimphu
BW|-24.650|25.917|Africa/Gaborone
BY|53.900|27.567|Europe/Minsk
BZ|17.500|-88.200|America/Belize
CA|47.567|-52.717|America/St_Johns
CA|44.650|-63.600|America/Halifax
CA|46.200|-59.950|America/Glace_Bay
CA|46.100|-64.783|America/Moncton
CA|53.333|-60.417|America/Goose_Bay
CA|51.417|-57.117|America/Blanc-Sablon
CA|43.650|-79.383|America/Toronto
CA|63.733|-68.467|America/Iqaluit
CA|48.759|-91.622|America/Atikokan
CA|49.883|-97.150|America/Winnipeg
CA|74.696|-94.829|America/Resolute
CA|62.817|-92.083|America/Rankin_Inlet
CA|50.400|-104.650|America/Regina
CA|50.283|-107.833|America/Swift_Current
CA|53.550|-113.467|America/Edmonton
CA|69.114|-105.053|America/Cambridge_Bay
CA|68.350|-133.717|America/Inuvik
CA|49.267|-123.117|America/Vancouver
CA|49.100|-116.517|America/Creston
CA|55.767|-120.233|America/Dawson_Creek
CA|58.800|-122.700|America/Fort_Nelson
CA|60.717|-135.050|America/Whitehorse
CA|64.067|-139.417|America/Dawson
CC|-12.167|96.917|Indian/Cocos
CD|-4.300|15.300|Africa/Kinshasa
CD|-11.667|27.467|Africa/Lubumbashi
CF|4.367|18.583|Africa/Bangui
CG|-4.267|15.283|Africa/Brazzaville
CH|47.383|8.533|Europe/Zurich
CI|5.317|-4.033|Africa/Abidjan
CK|-21.233|-159.767|Pacific/Rarotonga
CL|-33.450|-70.667|America/Santiago
CL|-45.567|-72.067|America/Coyhaique
CL|-53.150|-70.917|America/Punta_Arenas
CL|-27.150|-109.433|Pacific/Easter
CM|4.050|9.700|Africa/Douala
CN|31.233|121.467|Asia/Shanghai
CN|43.800|87.583|Asia/Urumqi
CO|4.600|-74.083|America/Bogota
CR|9.933|-84.083|America/Costa_Rica
CU|23.133|-82.367|America/Havana
CV|14.917|-23.517|Atlantic/Cape_Verde
CW|12.183|-69.000|America/Curacao
CX|-10.417|105.717|Indian/Christmas
CY|35.167|33.367|Asia/Nicosia
CY|35.117|33.950|Asia/Famagusta
CZ|50.083|14.433|Europe/Prague
DE|52.500|13.367|Europe/Berlin
DE|47.700|8.683|Europe/Busingen
DJ|11.600|43.150|Africa/Djibouti
DK|55.667|12.583|Europe/Copenhagen
DM|15.300|-61.400|America/Dominica
DO|18.467|-69.900|America/Santo_Domingo
DZ|36.783|3.050|Africa/Algiers
EC|-2.167|-79.833|America/Guayaquil
EC|-0.900|-89.600|Pacific/Galapagos
EE|59.417|24.750|Europe/Tallinn
EG|30.050|31.250|Africa/Cairo
EH|27.150|-13.200|Africa/El_Aaiun
ER|15.333|38.883|Africa/Asmara
ES|40.400|-3.683|Europe/Madrid
ES|35.883|-5.317|Africa/Ceuta
ES|28.100|-15.400|Atlantic/Canary
ET|9.033|38.700|Africa/Addis_Ababa
FI|60.167|24.967|Europe/Helsinki
FJ|-18.133|178.417|Pacific/Fiji
FK|-51.700|-57.850|Atlantic/Stanley
FM|7.417|151.783|Pacific/Chuuk
FM|6.967|158.217|Pacific/Pohnpei
FM|5.317|162.983|Pacific/Kosrae
FO|62.017|-6.767|Atlantic/Faroe
FR|48.867|2.333|Europe/Paris
GA|0.383|9.450|Africa/Libreville
GB|51.508|-0.125|Europe/London
GD|12.050|-61.750|America/Grenada
GE|41.717|44.817|Asia/Tbilisi
GF|4.933|-52.333|America/Cayenne
GG|49.455|-2.536|Europe/Guernsey
GH|5.550|-0.217|Africa/Accra
GI|36.133|-5.350|Europe/Gibraltar
GL|64.183|-51.733|America/Nuuk
GL|76.767|-18.667|America/Danmarkshavn
GL|70.483|-21.967|America/Scoresbysund
GL|76.567|-68.783|America/Thule
GM|13.467|-16.650|Africa/Banjul
GN|9.517|-13.717|Africa/Conakry
GP|16.233|-61.533|America/Guadeloupe
GQ|3.750|8.783|Africa/Malabo
GR|37.967|23.717|Europe/Athens
GS|-54.267|-36.533|Atlantic/South_Georgia
GT|14.633|-90.517|America/Guatemala
GU|13.467|144.750|Pacific/Guam
GW|11.850|-15.583|Africa/Bissau
GY|6.800|-58.167|America/Guyana
HK|22.283|114.150|Asia/Hong_Kong
HN|14.100|-87.217|America/Tegucigalpa
HR|45.800|15.967|Europe/Zagreb
HT|18.533|-72.333|America/Port-au-Prince
HU|47.500|19.083|Europe/Budapest
ID|-6.167|106.800|Asia/Jakarta
ID|-0.033|109.333|Asia/Pontianak
ID|-5.117|119.400|Asia/Makassar
ID|-2.533|140.700|Asia/Jayapura
IE|53.333|-6.250|Europe/Dublin
IL|31.781|35.224|Asia/Jerusalem
IM|54.150|-4.467|Europe/Isle_of_Man
IN|22.533|88.367|Asia/Kolkata
IO|-7.333|72.417|Indian/Chagos
IQ|33.350|44.417|Asia/Baghdad
IR|35.667|51.433|Asia/Tehran
IS|64.150|-21.850|Atlantic/Reykjavik
IT|41.900|12.483|Europe/Rome
JE|49.184|-2.107|Europe/Jersey
JM|17.968|-76.793|America/Jamaica
JO|31.950|35.933|Asia/Amman
JP|35.654|139.745|Asia/Tokyo
KE|-1.283|36.817|Africa/Nairobi
KG|42.900|74.600|Asia/Bishkek
KH|11.550|104.917|Asia/Phnom_Penh
KI|1.417|173.000|Pacific/Tarawa
KI|-2.783|-171.717|Pacific/Kanton
KI|1.867|-157.333|Pacific/Kiritimati
KM|-11.683|43.267|Indian/Comoro
KN|17.300|-62.717|America/St_Kitts
KP|39.017|125.750|Asia/Pyongyang
KR|37.550|126.967|Asia/Seoul
KW|29.333|47.983|Asia/Kuwait
KY|19.300|-81.383|America/Cayman
KZ|43.250|76.950|Asia/Almaty
KZ|44.800|65.467|Asia/Qyzylorda
KZ|53.200|63.617|Asia/Qostanay
KZ|50.283|57.167|Asia/Aqtobe
KZ|44.517|50.267|Asia/Aqtau
KZ|47.117|51.933|Asia/Atyrau
KZ|51.217|51.350|Asia/Oral
LA|17.967|102.600|Asia/Vientiane
LB|33.883|35.500|Asia/Beirut
LC|14.017|-61.000|America/St_Lucia
LI|47.150|9.517|Europe/Vaduz
LK|6.933|79.850|Asia/Colombo
LR|6.300|-10.783|Africa/Monrovia
LS|-29.467|27.500|Africa/Maseru
LT|54.683|25.317|Europe/Vilnius
LU|49.600|6.150|Europe/Luxembourg
LV|56.950|24.100|Europe/Riga
LY|32.900|13.183|Africa/Tripoli
MA|33.650|-7.583|Africa/Casablanca
MC|43.700|7.383|Europe/Monaco
MD|47.000|28.833|Europe/Chisinau
ME|42.433|19.267|Europe/Podgorica
MF|18.067|-63.083|America/Marigot
MG|-18.917|47.517|Indian/Antananarivo
MH|7.150|171.200|Pacific/Majuro
MH|9.083|167.333|Pacific/Kwajalein
MK|41.983|21.433|Europe/Skopje
ML|12.650|-8.000|Africa/Bamako
MM|16.783|96.167|Asia/Yangon
MN|47.917|106.883|Asia/Ulaanbaatar
MN|48.017|91.650|Asia/Hovd
MO|22.197|113.542|Asia/Macau
MP|15.200|145.750|Pacific/Saipan
MQ|14.600|-61.083|America/Martinique
MR|18.100|-15.950|Africa/Nouakchott
MS|16.717|-62.217|America/Montserrat
MT|35.900|14.517|Europe/Malta
MU|-20.167|57.500|Indian/Mauritius
MV|4.167|73.500|Indian/Maldives
MW|-15.783|35.000|Africa/Blantyre
MX|19.400|-99.150|America/Mexico_City
MX|21.083|-86.767|America/Cancun
MX|20.967|-89.617|America/Merida
MX|25.667|-100.317|America/Monterrey
MX|25.833|-97.500|America/Matamoros
MX|28.633|-106.083|America/Chihuahua
MX|31.733|-106.483|America/Ciudad_Juarez
MX|29.567|-104.417|America/Ojinaga
MX|23.217|-106.417|America/Mazatlan
MX|20.800|-105.250|America/Bahia_Banderas
MX|29.067|-110.967|America/Hermosillo
MX|32.533|-117.017|America/Tijuana
MY|3.167|101.700|Asia/Kuala_Lumpur
MY|1.550|110.333|Asia/Kuching
MZ|-25.967|32.583|Africa/Maputo
NA|-22.567|17.100|Africa/Windhoek
NC|-22.267|166.450|Pacific/Noumea
NE|13.517|2.117|Africa/Niamey
NF|-29.050|167.967|Pacific/Norfolk
NG|6.450|3.400|Africa/Lagos
NI|12.150|-86.283|America/Managua
NL|52.367|4.900|Europe/Amsterdam
NO|59.917|10.750|Europe/Oslo
NP|27.717|85.317|Asia/Kathmandu
NR|-0.517|166.917|Pacific/Nauru
NU|-19.017|-169.917|Pacific/Niue
NZ|-36.867|174.767|Pacific/Auckland
NZ|-43.950|-176.550|Pacific/Chatham
OM|23.600|58.583|Asia/Muscat
PA|8.967|-79.533|America/Panama
PE|-12.050|-77.050|America/Lima
PF|-17.533|-149.567|Pacific/Tahiti
PF|-9.000|-139.500|Pacific/Marquesas
PF|-23.133|-134.950|Pacific/Gambier
PG|-9.500|147.167|Pacific/Port_Moresby
PG|-6.217|155.567|Pacific/Bougainville
PH|14.587|120.968|Asia/Manila
PK|24.867|67.050|Asia/Karachi
PL|52.250|21.000|Europe/Warsaw
PM|47.050|-56.333|America/Miquelon
PN|-25.067|-130.083|Pacific/Pitcairn
PR|18.468|-66.106|America/Puerto_Rico
PS|31.500|34.467|Asia/Gaza
PS|31.533|35.095|Asia/Hebron
PT|38.717|-9.133|Europe/Lisbon
PT|32.633|-16.900|Atlantic/Madeira
PT|37.733|-25.667|Atlantic/Azores
PW|7.333|134.483|Pacific/Palau
PY|-25.267|-57.667|America/Asuncion
QA|25.283|51.533|Asia/Qatar
RE|-20.867|55.467|Indian/Reunion
RO|44.433|26.100|Europe/Bucharest
RS|44.833|20.500|Europe/Belgrade
RU|54.717|20.500|Europe/Kaliningrad
RU|55.756|37.618|Europe/Moscow
UA|44.950|34.100|Europe/Simferopol
RU|58.600|49.650|Europe/Kirov
RU|48.733|44.417|Europe/Volgograd
RU|46.350|48.050|Europe/Astrakhan
RU|51.567|46.033|Europe/Saratov
RU|54.333|48.400|Europe/Ulyanovsk
RU|53.200|50.150|Europe/Samara
RU|56.850|60.600|Asia/Yekaterinburg
RU|55.000|73.400|Asia/Omsk
RU|55.033|82.917|Asia/Novosibirsk
RU|53.367|83.750|Asia/Barnaul
RU|56.500|84.967|Asia/Tomsk
RU|53.750|87.117|Asia/Novokuznetsk
RU|56.017|92.833|Asia/Krasnoyarsk
RU|52.267|104.333|Asia/Irkutsk
RU|52.050|113.467|Asia/Chita
RU|62.000|129.667|Asia/Yakutsk
RU|62.656|135.554|Asia/Khandyga
RU|43.167|131.933|Asia/Vladivostok
RU|64.560|143.227|Asia/Ust-Nera
RU|59.567|150.800|Asia/Magadan
RU|46.967|142.700|Asia/Sakhalin
RU|67.467|153.717|Asia/Srednekolymsk
RU|53.017|158.650|Asia/Kamchatka
RU|64.750|177.483|Asia/Anadyr
RW|-1.950|30.067|Africa/Kigali
SA|24.633|46.717|Asia/Riyadh
SB|-9.533|160.200|Pacific/Guadalcanal
SC|-4.667|55.467|Indian/Mahe
SD|15.600|32.533|Africa/Khartoum
SE|59.333|18.050|Europe/Stockholm
SG|1.283|103.850|Asia/Singapore
SH|-15.917|-5.700|Atlantic/St_Helena
SI|46.050|14.517|Europe/Ljubljana
SJ|78.000|16.000|Arctic/Longyearbyen
SK|48.150|17.117|Europe/Bratislava
SL|8.500|-13.250|Africa/Freetown
SM|43.917|12.467|Europe/San_Marino
SN|14.667|-17.433|Africa/Dakar
SO|2.067|45.367|Africa/Mogadishu
SR|5.833|-55.167|America/Paramaribo
SS|4.850|31.617|Africa/Juba
ST|0.333|6.733|Africa/Sao_Tome
SV|13.700|-89.200|America/El_Salvador
SX|18.051|-63.047|America/Lower_Princes
SY|33.500|36.300|Asia/Damascus
SZ|-26.300|31.100|Africa/Mbabane
TC|21.467|-71.133|America/Grand_Turk
TD|12.117|15.050|Africa/Ndjamena
TF|-49.353|70.218|Indian/Kerguelen
TG|6.133|1.217|Africa/Lome
TH|13.750|100.517|Asia/Bangkok
TJ|38.583|68.800|Asia/Dushanbe
TK|-9.367|-171.233|Pacific/Fakaofo
TL|-8.550|125.583|Asia/Dili
TM|37.950|58.383|Asia/Ashgabat
TN|36.800|10.183|Africa/Tunis
TO|-21.133|-175.200|Pacific/Tongatapu
TR|41.017|28.967|Europe/Istanbul
TT|10.650|-61.517|America/Port_of_Spain
TV|-8.517|179.217|Pacific/Funafuti
TW|25.050|121.500|Asia/Taipei
TZ|-6.800|39.283|Africa/Dar_es_Salaam
UA|50.433|30.517|Europe/Kyiv
UG|0.317|32.417|Africa/Kampala
UM|28.217|-177.367|Pacific/Midway
UM|19.283|166.617|Pacific/Wake
US|40.714|-74.006|America/New_York
US|42.331|-83.046|America/Detroit
US|38.254|-85.759|America/Kentucky/Louisville
US|36.830|-84.849|America/Kentucky/Monticello
US|39.768|-86.158|America/Indiana/Indianapolis
US|38.677|-87.529|America/Indiana/Vincennes
US|41.051|-86.603|America/Indiana/Winamac
US|38.376|-86.345|America/Indiana/Marengo
US|38.492|-87.279|America/Indiana/Petersburg
US|38.748|-85.067|America/Indiana/Vevay
US|41.850|-87.650|America/Chicago
US|37.953|-86.761|America/Indiana/Tell_City
US|41.296|-86.625|America/Indiana/Knox
US|45.108|-87.614|America/Menominee
US|47.116|-101.299|America/North_Dakota/Center
US|46.845|-101.411|America/North_Dakota/New_Salem
US|47.264|-101.778|America/North_Dakota/Beulah
US|39.739|-104.984|America/Denver
US|43.614|-116.203|America/Boise
US|33.448|-112.073|America/Phoenix
US|34.052|-118.243|America/Los_Angeles
US|61.218|-149.900|America/Anchorage
US|58.302|-134.420|America/Juneau
US|57.176|-135.302|America/Sitka
US|55.127|-131.576|America/Metlakatla
US|59.547|-139.727|America/Yakutat
US|64.501|-165.406|America/Nome
US|51.880|-176.658|America/Adak
US|21.307|-157.858|Pacific/Honolulu
UY|-34.909|-56.213|America/Montevideo
UZ|39.667|66.800|Asia/Samarkand
UZ|41.333|69.300|Asia/Tashkent
VA|41.902|12.453|Europe/Vatican
VC|13.150|-61.233|America/St_Vincent
VE|10.500|-66.933|America/Caracas
VG|18.450|-64.617|America/Tortola
VI|18.350|-64.933|America/St_Thomas
VN|10.750|106.667|Asia/Ho_Chi_Minh
VU|-17.667|168.417|Pacific/Efate
WF|-13.300|-176.167|Pacific/Wallis
WS|-13.833|-171.733|Pacific/Apia
YE|12.750|45.200|Asia/Aden
YT|-12.783|45.233|Indian/Mayotte
ZA|-26.250|28.000|Africa/Johannesburg
ZM|-15.417|28.283|Africa/Lusaka
ZW|-17.833|31.050|Africa/Harare
"""
}
