package com.offlineai.assistant.llm

import com.google.ai.edge.litertlm.OpenApiTool
import org.json.JSONObject

/**
 * Lets the AI model ask the phone to do arithmetic ("function calling").
 * The model sends an expression; this code works it out exactly and hands the
 * result back, so sums are done by code and not by the model.
 *
 * @param onUsed called with the expression and its result, so the chat can show
 *   that the calculator was used.
 */
class CalculatorTool(private val onUsed: (expression: String, result: String) -> Unit) :
  OpenApiTool {

  override fun getToolDescriptionJsonString(): String = DESCRIPTION

  override fun execute(paramsJsonString: String): String {
    val expression =
      try {
        JSONObject(paramsJsonString).optString("expression", "")
      } catch (e: Exception) {
        ""
      }
    return try {
      val result = Calculator.evaluate(expression)
      onUsed(expression, result)
      JSONObject().put("result", result).toString()
    } catch (e: Calculator.CalcException) {
      JSONObject().put("error", e.message ?: "That cannot be calculated").toString()
    }
  }

  companion object {
    const val NAME = "calculate"

    private val DESCRIPTION =
      """
      {
        "name": "calculate",
        "description": "Works out an arithmetic expression exactly and returns the result. Use it for every calculation.",
        "parameters": {
          "type": "object",
          "properties": {
            "expression": {
              "type": "string",
              "description": "The arithmetic to work out, written with numbers and the symbols + - * / ^ ( ). Percent (15%), sqrt(x), abs(x), round(x, digits), min(), max() and pi are also supported. Unit conversions are written as 'amount unit to unit', for example '5 km to mi', '30 C to F' or '2.5 kg to lb', '1200 sqft to m2', '1.5 GB to MB', '32 psi to bar', '2 tola to grams', '1 troy oz to g', '500 kcal to kJ', '150 hp to kW', '90 min to hours' or fuel use '8 l/100km to km/l' and '30 mpg to l/100km'. Dates are written YYYY-MM-DD: 'days between 2026-12-20 and 2027-03-25' counts days, and '2026-12-20 + 90 days' (or weeks, months, years) gives the date and weekday; 'working days between 2026-12-21 and 2027-01-08' and '2026-12-24 + 10 working days' count Monday to Friday. From today's date: 'age of someone born 1990-05-14', 'days until 2027-02-08' or 'days since 2026-01-01'. World times: 'time in London' gives the time there now, and '3 pm Dubai to Manila' gives that time in another city, and 'time difference between Dubai and London' gives the hours between them. Hijri dates: 'today in hijri', '2026-12-20 to hijri' or '1 Ramadan 1448 to gregorian', and 'days until Ramadan' or 'days until Eid al-Fitr'. VAT (5% unless another rate is given): '200 with VAT', '210 including VAT' or 'VAT on 250'. Bills: 'split 450 between 4', '450 AED split 3 ways with 10% tip' or '15% tip on 380'. Percentages: '45 as a percent of 180' or 'percent change from 80 to 100'. Loans: 'monthly payment on 100000 at 4% for 5 years'. Interest on savings: '50000 at 6% for 10 years' (compounded yearly unless 'compounded monthly' is added), 'saving 1000 a month at 5% for 10 years' or 'start with 10000 and add 500 a month at 4% for 5 years'. Sun and Qibla, worked out on the phone for a city: 'sunrise in Dubai', 'sunset in Abu Dhabi tomorrow', 'sunrise and sunset in London on 2027-06-21' and 'qibla from Manila' (with no city, the phone's own city). UAE end-of-service gratuity from the monthly basic salary: 'gratuity on 10000 AED basic for 3 years 4 months' or 'gratuity on basic 8500 from 2019-03-01 to 2026-12-20' (or 'since 2019-03-01'), adding 'with 20 unpaid days' when there was unpaid leave. Comparing shop prices by unit: 'compare 1.5 kg for 12.50 and 2 kg for 15.75' or 'compare 12 rolls for 18.95, 32 rolls for 45' (grams, kg, ml, litres or pieces). Fuel for a drive: 'fuel cost for 250 km at 8 l/100km and 2.95 per litre' or 'petrol for a return trip of 120 km at 12 km/l, 2.85 a litre' (km or miles; L/100km, km/l or mpg). Amounts in words, as on a cheque: '1250.50 AED in words' or '75000 in words'. Example: (1250 * 3) / 4 + sqrt(16)"
            }
          },
          "required": ["expression"]
        }
      }
      """
        .trimIndent()
  }
}
